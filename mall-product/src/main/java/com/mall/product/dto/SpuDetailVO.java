package com.mall.product.dto;

import java.util.List;

/** 商品详情聚合：SPU + 可选 SKU 列表，整体缓存。 */
public record SpuDetailVO(SpuVO spu, List<SkuVO> skus) {
}
