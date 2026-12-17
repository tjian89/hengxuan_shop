package com.mall.inventory.dto;

public record StockVO(Long skuId, Integer totalStock, Integer availableStock, Integer lockedStock) {
}
