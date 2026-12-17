package com.mall.payment.controller;

import com.mall.common.result.Result;
import com.mall.common.security.UserContext;
import com.mall.payment.dto.CallbackRequest;
import com.mall.payment.dto.CreatePaymentRequest;
import com.mall.payment.dto.PaymentVO;
import com.mall.payment.service.PaymentService;
import com.mall.api.dto.PayInfoDTO;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;

@RestController
@RequestMapping("/api/payments")
public class PaymentController {

    private final PaymentService paymentService;

    public PaymentController(PaymentService paymentService) {
        this.paymentService = paymentService;
    }

    @PostMapping
    public Result<PayInfoDTO> create(@Valid @RequestBody CreatePaymentRequest request) {
        return Result.ok(paymentService.create(UserContext.requireUserId(), request));
    }

    @GetMapping("/{paymentNo}")
    public Result<PaymentVO> query(@PathVariable("paymentNo") String paymentNo) {
        return Result.ok(paymentService.query(paymentNo, UserContext.requireUserId()));
    }

    /** 渠道异步回调入口，网关白名单放行，安全性由验签保证。 */
    @PostMapping("/callback")
    public Result<String> callback(@Valid @RequestBody CallbackRequest request) {
        paymentService.handleCallback(request);
        return Result.ok("SUCCESS");
    }

    /**
     * Demo 模拟支付：代替真实渠道把"支付成功"回调打回本服务。
     * 生产环境必须删除该接口。
     */
    @PostMapping("/mock-pay")
    public Result<String> mockPay(@RequestParam("paymentNo") String paymentNo) {
        PaymentVO payment = paymentService.query(paymentNo, UserContext.requireUserId());
        String tradeNo = "MOCK" + System.currentTimeMillis();
        String sign = paymentService.sign(paymentNo, tradeNo, payment.amount());
        paymentService.handleCallback(new CallbackRequest(paymentNo, tradeNo,
                payment.amount() == null ? BigDecimal.ZERO : payment.amount(), sign));
        return Result.ok(tradeNo);
    }
}
