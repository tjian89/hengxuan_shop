package com.mall.order.dto;

import java.math.BigDecimal;

public record OrderItemVO(
        Long skuId,
        String title,
        String image,
        BigDecimal price,
        Integer quantity,
        BigDecimal amount) {
}
