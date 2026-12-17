package com.mall.cart.dto;

import java.math.BigDecimal;
import java.util.List;

public record CartVO(List<CartItemVO> items, BigDecimal totalAmount, int totalQuantity) {
}
