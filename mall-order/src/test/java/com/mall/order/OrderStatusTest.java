package com.mall.order;

import com.mall.common.result.BizException;
import com.mall.order.enums.OrderStatus;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** 订单状态机是交易正确性的第一道闸门，单测覆盖全部合法/非法迁移。 */
class OrderStatusTest {

    @Test
    @DisplayName("待支付可以支付、取消、超时关闭")
    void pendingCanTransit() {
        assertTrue(OrderStatus.PENDING_PAYMENT.canTransitTo(OrderStatus.PAID));
        assertTrue(OrderStatus.PENDING_PAYMENT.canTransitTo(OrderStatus.CANCELLED));
        assertTrue(OrderStatus.PENDING_PAYMENT.canTransitTo(OrderStatus.CLOSED));
    }

    @Test
    @DisplayName("已支付不可直接取消或关闭（必须走退款）")
    void paidCannotCancel() {
        assertFalse(OrderStatus.PAID.canTransitTo(OrderStatus.CANCELLED));
        assertFalse(OrderStatus.PAID.canTransitTo(OrderStatus.CLOSED));
        assertThrows(BizException.class, () -> OrderStatus.PAID.assertCanTransitTo(OrderStatus.CANCELLED));
    }

    @Test
    @DisplayName("正向流程：支付 -> 发货 -> 完成")
    void happyPath() {
        assertTrue(OrderStatus.PAID.canTransitTo(OrderStatus.SHIPPED));
        assertTrue(OrderStatus.SHIPPED.canTransitTo(OrderStatus.COMPLETED));
        assertFalse(OrderStatus.COMPLETED.canTransitTo(OrderStatus.COMPLETED));
    }

    @Test
    @DisplayName("终态不可再流转")
    void finalStatesAreClosed() {
        for (OrderStatus status : new OrderStatus[]{OrderStatus.COMPLETED, OrderStatus.CANCELLED, OrderStatus.CLOSED}) {
            for (OrderStatus target : OrderStatus.values()) {
                assertFalse(status.canTransitTo(target), status + " 不应能迁移到 " + target);
            }
        }
    }

    @Test
    @DisplayName("非法状态值抛业务异常而不是 IllegalArgumentException")
    void unknownStatus() {
        BizException ex = assertThrows(BizException.class, () -> OrderStatus.of("NOT_EXIST"));
        assertEquals(51201, ex.getCode());
    }
}
