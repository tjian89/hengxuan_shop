package com.mall.order.service;

import com.baomidou.mybatisplus.core.toolkit.IdWorker;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.mall.api.client.InventoryApi;
import com.mall.api.client.ProductApi;
import com.mall.api.client.UserApi;
import com.mall.api.dto.AddressDTO;
import com.mall.api.dto.OrderBriefDTO;
import com.mall.api.dto.SkuDTO;
import com.mall.api.dto.StockChangeRequest;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.common.result.PageResult;
import com.mall.common.result.Result;
import com.mall.order.config.OrderProperties;
import com.mall.order.dto.CreateOrderRequest;
import com.mall.order.dto.OrderDetailVO;
import com.mall.order.dto.OrderItemRequest;
import com.mall.order.dto.OrderItemVO;
import com.mall.order.dto.OrderVO;
import com.mall.order.entity.Order;
import com.mall.order.entity.OrderItem;
import com.mall.order.entity.OrderStatusLog;
import com.mall.order.enums.OrderStatus;
import com.mall.order.mapper.OrderItemMapper;
import com.mall.order.mapper.OrderMapper;
import com.mall.order.mapper.OrderStatusLogMapper;
import io.seata.spring.annotation.GlobalTransactional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 订单编排服务。
 *
 * 一致性策略：
 * 1) 下单：Seata AT 全局事务覆盖「订单落库 + 库存扣减」，任一失败整体回滚；
 * 2) 幂等：submitToken + Redis SETNX，重复提交返回同一笔订单；
 * 3) 状态变更：全部使用 status CAS（update ... where status = 旧状态），避免并发覆盖；
 * 4) 事件：本地消息表随业务事务一起提交，异步投递（最终一致）；
 * 5) 超时：定时扫描待支付且已过期的订单，CAS 关闭并回补库存。
 */
@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);
    private static final String IDEM_PREFIX = "mall:idem:order:";
    private static final String PROCESSING = "PROCESSING";
    private static final DateTimeFormatter ORDER_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final OrderMapper orderMapper;
    private final OrderItemMapper orderItemMapper;
    private final OrderStatusLogMapper statusLogMapper;
    private final OutboxService outboxService;
    private final UserApi userApi;
    private final ProductApi productApi;
    private final InventoryApi inventoryApi;
    private final StringRedisTemplate redis;
    private final OrderProperties properties;

    public OrderService(OrderMapper orderMapper, OrderItemMapper orderItemMapper,
                        OrderStatusLogMapper statusLogMapper, OutboxService outboxService,
                        UserApi userApi, ProductApi productApi, InventoryApi inventoryApi,
                        StringRedisTemplate redis, OrderProperties properties) {
        this.orderMapper = orderMapper;
        this.orderItemMapper = orderItemMapper;
        this.statusLogMapper = statusLogMapper;
        this.outboxService = outboxService;
        this.userApi = userApi;
        this.productApi = productApi;
        this.inventoryApi = inventoryApi;
        this.redis = redis;
        this.properties = properties;
    }

    public String newSubmitToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    @GlobalTransactional(name = "mall-create-order", rollbackFor = Exception.class)
    public OrderVO create(CreateOrderRequest request, Long userId) {
        String idemKey = IDEM_PREFIX + userId + ":" + request.submitToken();
        OrderVO previous = resolveIdempotent(idemKey);
        if (previous != null) {
            return previous;
        }
        try {
            AddressDTO address = fetchAddress(userId, request.addressId());
            Map<Long, SkuDTO> skus = fetchSkus(request.items());

            List<OrderItem> items = new ArrayList<>(request.items().size());
            BigDecimal totalAmount = BigDecimal.ZERO;
            for (OrderItemRequest line : request.items()) {
                SkuDTO sku = skus.get(line.skuId());
                if (sku == null) {
                    throw new BizException(ErrorCode.PRODUCT_NOT_FOUND, "商品已下架，请重新选择: " + line.skuId());
                }
                BigDecimal lineAmount = sku.price()
                        .multiply(BigDecimal.valueOf(line.quantity()))
                        .setScale(2, RoundingMode.HALF_UP);
                OrderItem item = new OrderItem();
                item.setSkuId(sku.skuId());
                item.setSpuId(sku.spuId());
                item.setSkuTitle(sku.title());
                item.setSkuImage(sku.image());
                item.setPrice(sku.price());
                item.setQuantity(line.quantity());
                item.setTotalAmount(lineAmount);
                item.setCreatedAt(LocalDateTime.now());
                items.add(item);
                totalAmount = totalAmount.add(lineAmount);
            }
            totalAmount = totalAmount.setScale(2, RoundingMode.HALF_UP);

            BigDecimal freight = totalAmount.compareTo(properties.freeFreightThreshold()) >= 0
                    ? BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
                    : properties.freightAmount().setScale(2, RoundingMode.HALF_UP);
            BigDecimal payAmount = totalAmount.add(freight).setScale(2, RoundingMode.HALF_UP);

            LocalDateTime now = LocalDateTime.now();
            String orderNo = nextOrderNo();
            Order order = new Order();
            order.setOrderNo(orderNo);
            order.setUserId(userId);
            order.setStatus(OrderStatus.PENDING_PAYMENT.name());
            order.setTotalAmount(totalAmount);
            order.setFreightAmount(freight);
            order.setPayAmount(payAmount);
            order.setExpireTime(now.plusMinutes(properties.payTimeoutMinutes()));
            order.setReceiverName(address.receiver());
            order.setReceiverPhone(address.phone());
            order.setReceiverProvince(address.province());
            order.setReceiverCity(address.city());
            order.setReceiverDistrict(address.district());
            order.setReceiverDetail(address.detail());
            order.setRemark(request.remark());
            order.setCreatedAt(now);
            order.setUpdatedAt(now);
            orderMapper.insert(order);

            for (OrderItem item : items) {
                item.setOrderId(order.getId());
                item.setOrderNo(orderNo);
                orderItemMapper.insert(item);
            }

            // 库存扣减（Seata 分支事务）：失败会抛异常，订单与明细一起回滚
            List<StockChangeRequest.StockItem> stockItems = items.stream()
                    .map(i -> new StockChangeRequest.StockItem(i.getSkuId(), i.getQuantity()))
                    .toList();
            requireSuccess(inventoryApi.deduct(StockChangeRequest.of(orderNo, stockItems)), "库存扣减失败");

            writeStatusLog(orderNo, null, OrderStatus.PENDING_PAYMENT.name(), "USER:" + userId, null);
            Map<String, Object> event = new HashMap<>();
            event.put("orderNo", orderNo);
            event.put("userId", userId);
            event.put("payAmount", payAmount);
            event.put("expireTime", order.getExpireTime().toString());
            outboxService.append("mall.order.created", orderNo, event);

            redis.opsForValue().set(idemKey, orderNo, Duration.ofMinutes(10));
            log.info("[order] 创建成功 orderNo={} userId={} payAmount={}", orderNo, userId, payAmount);
            return new OrderVO(orderNo, payAmount, order.getExpireTime(), OrderStatus.PENDING_PAYMENT.name());
        } catch (RuntimeException e) {
            // 失败释放幂等令牌，允许用户修正后重新提交
            redis.delete(idemKey);
            throw e;
        }
    }

    /** 支付回调入口：幂等，重复通知直接返回成功。 */
    public void markPaid(String orderNo, String tradeNo) {
        Order order = requireByNo(orderNo);
        if (OrderStatus.PAID.name().equals(order.getStatus())) {
            log.info("[order] 重复支付通知，忽略 orderNo={} tradeNo={}", orderNo, tradeNo);
            return;
        }
        OrderStatus from = OrderStatus.of(order.getStatus());
        from.assertCanTransitTo(OrderStatus.PAID);

        boolean updated = casStatus(orderNo, from, OrderStatus.PAID, null, null, "MOCK");
        if (!updated) {
            Order latest = requireByNo(orderNo);
            if (!OrderStatus.PAID.name().equals(latest.getStatus())) {
                throw new BizException(ErrorCode.ORDER_STATUS_ILLEGAL, "订单状态已变更");
            }
            return;
        }
        writeStatusLog(orderNo, from.name(), OrderStatus.PAID.name(), "PAYMENT", tradeNo);
        Map<String, Object> event = new HashMap<>();
        event.put("orderNo", orderNo);
        event.put("tradeNo", tradeNo);
        event.put("userId", order.getUserId());
        outboxService.append("mall.order.paid", orderNo, event);
        log.info("[order] 支付成功 orderNo={} tradeNo={}", orderNo, tradeNo);
    }

    /** 用户主动取消（仅待支付可取消）。 */
    @GlobalTransactional(name = "mall-cancel-order", rollbackFor = Exception.class)
    public void cancel(String orderNo, Long userId, String reason) {
        Order order = requireByNo(orderNo);
        if (!order.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权操作他人订单");
        }
        transitAndRelease(order, OrderStatus.CANCELLED, "USER:" + userId, reason);
    }

    /** 超时未支付关单，由定时任务调用。 */
    @GlobalTransactional(name = "mall-close-order", rollbackFor = Exception.class)
    public void closeExpired(String orderNo) {
        Order order = requireByNo(orderNo);
        transitAndRelease(order, OrderStatus.CLOSED, "SYSTEM", "超时未支付，自动关闭");
    }

    public OrderDetailVO detail(String orderNo, Long userId) {
        Order order = requireByNo(orderNo);
        if (userId != null && !order.getUserId().equals(userId)) {
            throw new BizException(ErrorCode.FORBIDDEN);
        }
        List<OrderItemVO> items = orderItems(orderNo).stream()
                .map(i -> new OrderItemVO(i.getSkuId(), i.getSkuTitle(), i.getSkuImage(),
                        i.getPrice(), i.getQuantity(), i.getTotalAmount()))
                .toList();
        String address = "%s%s%s%s".formatted(order.getReceiverProvince(), order.getReceiverCity(),
                order.getReceiverDistrict(), order.getReceiverDetail());
        return new OrderDetailVO(order.getOrderNo(), order.getStatus(),
                OrderStatus.of(order.getStatus()).label(),
                order.getTotalAmount(), order.getFreightAmount(), order.getPayAmount(),
                order.getReceiverName(), order.getReceiverPhone(), address, items,
                order.getCreatedAt(), order.getExpireTime(), order.getPayTime());
    }

    public PageResult<OrderVO> page(Long userId, long current, long size) {
        Page<Order> page = orderMapper.selectPage(
                new Page<>(Math.max(current, 1), Math.min(Math.max(size, 1), 50)),
                Wrappers.<Order>lambdaQuery()
                        .eq(Order::getUserId, userId)
                        .orderByDesc(Order::getId));
        List<OrderVO> records = page.getRecords().stream()
                .map(o -> new OrderVO(o.getOrderNo(), o.getPayAmount(), o.getExpireTime(), o.getStatus()))
                .toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /** 支付服务查询订单摘要，用于金额校验。 */
    public OrderBriefDTO brief(String orderNo) {
        Order order = requireByNo(orderNo);
        long expireAt = order.getExpireTime() == null ? 0L
                : order.getExpireTime().atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
        return new OrderBriefDTO(order.getOrderNo(), order.getUserId(), order.getPayAmount(),
                order.getStatus(), expireAt);
    }

    // ---------------------------------------------------------------- 内部方法

    private void transitAndRelease(Order order, OrderStatus target, String operator, String reason) {
        OrderStatus from = OrderStatus.of(order.getStatus());
        from.assertCanTransitTo(target);
        boolean updated = casStatus(order.getOrderNo(), from, target, LocalDateTime.now(), reason, null);
        if (!updated) {
            throw new BizException(ErrorCode.DATA_CONFLICT, "订单状态已变更，请刷新后重试");
        }
        // 回补库存：与状态变更同属全局事务
        List<StockChangeRequest.StockItem> stockItems = orderItems(order.getOrderNo()).stream()
                .map(i -> new StockChangeRequest.StockItem(i.getSkuId(), i.getQuantity()))
                .toList();
        requireSuccess(inventoryApi.release(StockChangeRequest.of(order.getOrderNo(), stockItems)), "库存回补失败");

        writeStatusLog(order.getOrderNo(), from.name(), target.name(), operator, reason);
        Map<String, Object> event = new HashMap<>();
        event.put("orderNo", order.getOrderNo());
        event.put("status", target.name());
        event.put("reason", reason);
        outboxService.append("mall.order.closed", order.getOrderNo(), event);
        log.info("[order] 状态流转 {} -> {} orderNo={} operator={}", from, target, order.getOrderNo(), operator);
    }

    private boolean casStatus(String orderNo, OrderStatus from, OrderStatus to,
                              LocalDateTime closeTime, String reason, String payType) {
        var wrapper = Wrappers.<Order>lambdaUpdate()
                .eq(Order::getOrderNo, orderNo)
                .eq(Order::getStatus, from.name())
                .set(Order::getStatus, to.name())
                .set(Order::getUpdatedAt, LocalDateTime.now());
        if (to == OrderStatus.PAID) {
            wrapper.set(Order::getPayTime, LocalDateTime.now());
            if (payType != null) {
                wrapper.set(Order::getPayType, payType);
            }
        }
        if (closeTime != null) {
            wrapper.set(Order::getCloseTime, closeTime).set(Order::getCloseReason, reason);
        }
        return orderMapper.update(null, wrapper) == 1;
    }

    private OrderVO resolveIdempotent(String idemKey) {
        Boolean acquired = redis.opsForValue()
                .setIfAbsent(idemKey, PROCESSING, Duration.ofMinutes(10));
        if (Boolean.TRUE.equals(acquired)) {
            return null;
        }
        String value = redis.opsForValue().get(idemKey);
        if (value == null) {
            throw new BizException(ErrorCode.DUPLICATE_REQUEST);
        }
        if (PROCESSING.equals(value)) {
            throw new BizException(ErrorCode.DUPLICATE_REQUEST, "订单正在处理中，请勿重复提交");
        }
        Order existed = findByNo(value);
        if (existed == null) {
            throw new BizException(ErrorCode.DUPLICATE_REQUEST);
        }
        return new OrderVO(existed.getOrderNo(), existed.getPayAmount(),
                existed.getExpireTime(), existed.getStatus());
    }

    private AddressDTO fetchAddress(Long userId, Long addressId) {
        try {
            AddressDTO address = userApi.findAddress(userId, addressId).getDataOrThrow();
            if (address == null) {
                throw new BizException(ErrorCode.ADDRESS_NOT_FOUND);
            }
            return address;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("[order] 用户服务调用失败 addressId={}", addressId, e);
            throw new BizException(ErrorCode.REMOTE_CALL_ERROR, "收货地址加载失败，请稍后重试");
        }
    }

    private Map<Long, SkuDTO> fetchSkus(List<OrderItemRequest> items) {
        List<Long> skuIds = items.stream().map(OrderItemRequest::skuId).distinct().toList();
        try {
            List<SkuDTO> skus = productApi.listSkus(skuIds).getDataOrThrow();
            return skus.stream().collect(Collectors.toMap(SkuDTO::skuId, Function.identity()));
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            log.error("[order] 商品服务调用失败 skuIds={}", skuIds, e);
            throw new BizException(ErrorCode.REMOTE_CALL_ERROR, "商品信息加载失败，请稍后重试");
        }
    }

    private void requireSuccess(Result<Void> result, String message) {
        if (result == null) {
            throw new BizException(ErrorCode.REMOTE_CALL_ERROR, message);
        }
        if (!result.isSuccess()) {
            throw new BizException(result.code(), result.message());
        }
    }

    private Order requireByNo(String orderNo) {
        Order order = findByNo(orderNo);
        if (order == null) {
            throw new BizException(ErrorCode.ORDER_NOT_FOUND);
        }
        return order;
    }

    private Order findByNo(String orderNo) {
        return orderMapper.selectOne(Wrappers.<Order>lambdaQuery()
                .eq(Order::getOrderNo, orderNo).last("limit 1"));
    }

    private List<OrderItem> orderItems(String orderNo) {
        return orderItemMapper.selectList(Wrappers.<OrderItem>lambdaQuery()
                .eq(OrderItem::getOrderNo, orderNo));
    }

    private void writeStatusLog(String orderNo, String from, String to, String operator, String reason) {
        OrderStatusLog entry = new OrderStatusLog();
        entry.setOrderNo(orderNo);
        entry.setFromStatus(from);
        entry.setToStatus(to);
        entry.setOperator(operator);
        entry.setReason(reason);
        entry.setCreatedAt(LocalDateTime.now());
        statusLogMapper.insert(entry);
    }

    private String nextOrderNo() {
        String snowflake = IdWorker.getIdStr();
        return "O" + LocalDateTime.now().format(ORDER_NO_FORMAT) + snowflake.substring(snowflake.length() - 7);
    }
}
