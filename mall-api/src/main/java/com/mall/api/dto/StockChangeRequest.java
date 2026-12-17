package com.mall.api.dto;

import java.util.List;

/**
 * 库存变更指令。orderNo 为幂等键：同一订单同一 SKU 的扣减/回滚只会生效一次。
 */
public record StockChangeRequest(String orderNo, List<StockItem> items) {

    public record StockItem(Long skuId, Integer quantity) {
    }

    public static StockChangeRequest of(String orderNo, List<StockItem> items) {
        return new StockChangeRequest(orderNo, items);
    }
}
