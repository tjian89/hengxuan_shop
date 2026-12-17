package com.mall.api.client;

import com.mall.api.dto.SkuDTO;
import com.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

import java.util.List;

/**
 * 商品域只读契约。订单/购物车通过它取价格快照，避免跨库直连。
 */
@FeignClient(name = "mall-product", path = "/internal/products", contextId = "productApi")
public interface ProductApi {

    @PostMapping("/skus")
    Result<List<SkuDTO>> listSkus(@RequestBody List<Long> skuIds);
}
