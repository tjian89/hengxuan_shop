package com.mall.order.enums;

import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;

import java.util.Map;
import java.util.Set;

/**
 * 订单状态机。所有状态变更必须经过 canTransitTo 校验，禁止业务代码直接 set status。
 *
 * PENDING_PAYMENT -> PAID -> SHIPPED -> COMPLETED
 *        |              |
 *        -> CANCELLED   -> CLOSED(用户已付款后关闭需走退款，当前返回不可流转)
 *        -> CLOSED(超时未支付)
 */
public enum OrderStatus {

    PENDING_PAYMENT("待支付"),
    PAID("已支付"),
    SHIPPED("已发货"),
    COMPLETED("已完成"),
    CANCELLED("已取消"),
    CLOSED("已关闭");

    private final String label;

    OrderStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    private static final Map<OrderStatus, Set<OrderStatus>> TRANSITIONS = Map.of(
            PENDING_PAYMENT, Set.of(PAID, CANCELLED, CLOSED),
            PAID, Set.of(SHIPPED),
            SHIPPED, Set.of(COMPLETED),
            COMPLETED, Set.of(),
            CANCELLED, Set.of(),
            CLOSED, Set.of());

    public boolean canTransitTo(OrderStatus target) {
        return TRANSITIONS.getOrDefault(this, Set.of()).contains(target);
    }

    public void assertCanTransitTo(OrderStatus target) {
        if (!canTransitTo(target)) {
            throw new BizException(ErrorCode.ORDER_STATUS_ILLEGAL,
                    "订单状态不允许从 %s 变更为 %s".formatted(label, target.label));
        }
    }

    public static OrderStatus of(String value) {
        try {
            return OrderStatus.valueOf(value);
        } catch (IllegalArgumentException e) {
            throw new BizException(ErrorCode.ORDER_STATUS_ILLEGAL, "未知订单状态: " + value);
        }
    }
}
