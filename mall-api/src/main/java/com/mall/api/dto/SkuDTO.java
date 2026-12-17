package com.mall.api.dto;

import java.math.BigDecimal;

/**
 * SKU 快照。订单、购物车落库前必须以此为准，禁止信任前端传入的价格。
 */
public record SkuDTO(
        Long skuId,
        Long spuId,
        String spuName,
        String title,
        String image,
        BigDecimal price,
        Integer status) {
}
