package com.mall.product.dto;

import java.math.BigDecimal;

public record SkuVO(Long id, Long spuId, String title, String image, BigDecimal price, String specs) {
}
