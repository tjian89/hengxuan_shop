package com.mall.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

public record OrderDetailVO(
        String orderNo,
        String status,
        String statusLabel,
        BigDecimal totalAmount,
        BigDecimal freightAmount,
        BigDecimal payAmount,
        String receiverName,
        String receiverPhone,
        String receiverAddress,
        List<OrderItemVO> items,
        LocalDateTime createdAt,
        LocalDateTime expireTime,
        LocalDateTime payTime) {
}
