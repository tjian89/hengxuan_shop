package com.mall.order.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 下单入参。submitToken 由前端在进入结算页时向后端申请（GET /api/orders/submit-token），
 * 同一 token 重复提交只会生成一笔订单。
 */
public record CreateOrderRequest(
        @NotNull(message = "收货地址不能为空") Long addressId,
        @NotEmpty(message = "订单商品不能为空") @Valid List<OrderItemRequest> items,
        @Size(max = 200, message = "备注不能超过 200 字") String remark,
        @NotBlank(message = "submitToken 不能为空") String submitToken) {
}
