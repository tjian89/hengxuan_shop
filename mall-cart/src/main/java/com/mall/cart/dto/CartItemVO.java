package com.mall.cart.dto;

import java.math.BigDecimal;

/**
 * 购物车行。valid=false 表示商品下架/删除，前端置灰并提示，不影响其他行结算。
 */
public record CartItemVO(
        Long skuId,
        String title,
        String image,
        BigDecimal price,
        int quantity,
        boolean valid,
        BigDecimal amount) {
}
