package com.mall.payment.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mall.api.client.OrderApi;
import com.mall.api.dto.OrderBriefDTO;
import com.mall.api.dto.PayInfoDTO;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.common.result.Result;
import com.mall.payment.config.PaymentProperties;
import com.mall.payment.dto.CallbackRequest;
import com.mall.payment.dto.CreatePaymentRequest;
import com.mall.payment.dto.PaymentVO;
import com.mall.payment.entity.Payment;
import com.mall.payment.mapper.PaymentMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.List;

/**
 * 支付服务。
 *
 * 一致性设计：
 * - 支付单状态用 CAS（where status = 'UNPAID'）更新，重复回调只生效一次；
 * - 金额以订单服务返回为准，回调金额必须完全一致；
 * - 回调验签使用 HMAC-SHA256 + 常量时间比较；
 * - 本地记录 notify_status，订单通知失败由定时任务补偿（保证最终一致）。
 */
@Service
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);
    private static final String PENDING = "PENDING_PAYMENT";

    private final PaymentMapper paymentMapper;
    private final OrderApi orderApi;
    private final PaymentProperties properties;

    public PaymentService(PaymentMapper paymentMapper, OrderApi orderApi, PaymentProperties properties) {
        this.paymentMapper = paymentMapper;
        this.orderApi = orderApi;
        this.properties = properties;
    }

    @Transactional(rollbackFor = Exception.class)
    public PayInfoDTO create(Long userId, CreatePaymentRequest request) {
        OrderBriefDTO order = fetchOrder(request.orderNo());
        if (!order.userId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权支付他人订单");
        }
        if (!PENDING.equals(order.status())) {
            throw new BizException(ErrorCode.ORDER_STATUS_ILLEGAL, "订单当前状态不可支付");
        }

        Payment existing = paymentMapper.selectOne(Wrappers.<Payment>lambdaQuery()
                .eq(Payment::getOrderNo, order.orderNo())
                .eq(Payment::getStatus, Payment.STATUS_UNPAID)
                .orderByDesc(Payment::getId)
                .last("limit 1"));
        if (existing != null) {
            return toPayInfo(existing);
        }

        LocalDateTime now = LocalDateTime.now();
        Payment payment = new Payment();
        payment.setPaymentNo(nextPaymentNo());
        payment.setOrderNo(order.orderNo());
        payment.setUserId(userId);
        payment.setAmount(order.payAmount().setScale(2, RoundingMode.HALF_UP));
        payment.setChannel(request.channel() == null ? "MOCK" : request.channel());
        payment.setStatus(Payment.STATUS_UNPAID);
        payment.setNotifyStatus(Payment.NOTIFY_PENDING);
        payment.setCreatedAt(now);
        payment.setUpdatedAt(now);
        paymentMapper.insert(payment);
        log.info("[payment] 创建支付单 paymentNo={} orderNo={} amount={}",
                payment.getPaymentNo(), payment.getOrderNo(), payment.getAmount());
        return toPayInfo(payment);
    }

    @Transactional(rollbackFor = Exception.class)
    public void handleCallback(CallbackRequest request) {
        verifySign(request);
        Payment payment = findByNo(request.paymentNo());
        if (payment.getAmount().compareTo(request.amount().setScale(2, RoundingMode.HALF_UP)) != 0) {
            throw new BizException(ErrorCode.PAY_AMOUNT_MISMATCH);
        }
        if (Payment.STATUS_PAID.equals(payment.getStatus())) {
            // 重复回调：仅补一次订单通知
            notifyOrder(payment);
            return;
        }

        int rows = paymentMapper.update(null, Wrappers.<Payment>lambdaUpdate()
                .eq(Payment::getPaymentNo, request.paymentNo())
                .eq(Payment::getStatus, Payment.STATUS_UNPAID)
                .set(Payment::getStatus, Payment.STATUS_PAID)
                .set(Payment::getTradeNo, request.tradeNo())
                .set(Payment::getPaidAt, LocalDateTime.now())
                .set(Payment::getNotifyStatus, Payment.NOTIFY_PENDING)
                .set(Payment::getUpdatedAt, LocalDateTime.now()));
        if (rows == 0) {
            log.info("[payment] 并发回调已处理 paymentNo={}", request.paymentNo());
            return;
        }
        Payment latest = findByNo(request.paymentNo());
        notifyOrder(latest);
    }

    public PaymentVO query(String paymentNo, Long userId) {
        Payment payment = findByNo(paymentNo);
        if (!payment.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        return new PaymentVO(payment.getPaymentNo(), payment.getOrderNo(), payment.getAmount(),
                payment.getStatus(), payment.getTradeNo(), payUrl(payment));
    }

    /** 生成渠道签名，demo 环境用于模拟回调，生产不对外暴露。 */
    public String sign(String paymentNo, String tradeNo, BigDecimal amount) {
        String raw = paymentNo + "|" + tradeNo + "|" + amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(properties.callbackSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return HexFormat.of().formatHex(mac.doFinal(raw.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new BizException(ErrorCode.PAY_CHANNEL_ERROR, "签名计算失败");
        }
    }

    @Scheduled(fixedDelayString = "${mall.payment.notify-interval-ms:10000}")
    public void retryNotify() {
        List<Payment> pending = paymentMapper.selectList(Wrappers.<Payment>lambdaQuery()
                .eq(Payment::getStatus, Payment.STATUS_PAID)
                .eq(Payment::getNotifyStatus, Payment.NOTIFY_PENDING)
                .orderByAsc(Payment::getId)
                .last("limit 100"));
        for (Payment payment : pending) {
            notifyOrder(payment);
        }
    }

    private void notifyOrder(Payment payment) {
        if (payment.getNotifyStatus() != null && payment.getNotifyStatus() == Payment.NOTIFY_DONE) {
            return;
        }
        String tradeNo = payment.getTradeNo() == null ? payment.getPaymentNo() : payment.getTradeNo();
        try {
            Result<Void> result = orderApi.markPaid(payment.getOrderNo(), tradeNo);
            if (result != null && result.isSuccess()) {
                Payment patch = new Payment();
                patch.setId(payment.getId());
                patch.setNotifyStatus(Payment.NOTIFY_DONE);
                patch.setUpdatedAt(LocalDateTime.now());
                paymentMapper.updateById(patch);
                log.info("[payment] 订单通知成功 orderNo={}", payment.getOrderNo());
                return;
            }
            log.warn("[payment] 订单通知被拒绝 orderNo={} msg={}", payment.getOrderNo(),
                    result == null ? "empty" : result.message());
        } catch (Exception e) {
            log.warn("[payment] 订单通知异常 orderNo={} msg={}", payment.getOrderNo(), e.getMessage());
        }
    }

    private OrderBriefDTO fetchOrder(String orderNo) {
        try {
            OrderBriefDTO order = orderApi.get(orderNo).getDataOrThrow();
            if (order == null) {
                throw new BizException(ErrorCode.ORDER_NOT_FOUND);
            }
            return order;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("[payment] 订单服务调用失败 orderNo={}", orderNo, e);
            throw new BizException(ErrorCode.REMOTE_CALL_ERROR, "订单信息加载失败");
        }
    }

    private Payment findByNo(String paymentNo) {
        Payment payment = paymentMapper.selectOne(Wrappers.<Payment>lambdaQuery()
                .eq(Payment::getPaymentNo, paymentNo).last("limit 1"));
        if (payment == null) {
            throw new BizException(ErrorCode.PAYMENT_NOT_FOUND);
        }
        return payment;
    }

    private void verifySign(CallbackRequest request) {
        String expected = sign(request.paymentNo(), request.tradeNo(), request.amount());
        boolean matched = MessageDigest.isEqual(
                expected.getBytes(StandardCharsets.UTF_8),
                request.sign().toLowerCase().getBytes(StandardCharsets.UTF_8));
        if (!matched) {
            throw new BizException(ErrorCode.PAY_SIGN_INVALID);
        }
    }

    private PayInfoDTO toPayInfo(Payment payment) {
        return new PayInfoDTO(payment.getPaymentNo(), payment.getOrderNo(), payment.getAmount(), payUrl(payment));
    }

    private String payUrl(Payment payment) {
        return "mock://pay?paymentNo=" + payment.getPaymentNo();
    }

    private String nextPaymentNo() {
        return "P" + System.currentTimeMillis()
                + String.format("%04d", java.util.concurrent.ThreadLocalRandom.current().nextInt(10000));
    }
}
