package com.mall.product.controller;

import com.mall.api.dto.SkuDTO;
import com.mall.common.result.Result;
import com.mall.product.service.ProductService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/internal/products")
public class InternalProductController {

    private final ProductService productService;

    public InternalProductController(ProductService productService) {
        this.productService = productService;
    }

    /** 批量取 SKU 快照，供订单算价、购物车展示。 */
    @PostMapping("/skus")
    public Result<List<SkuDTO>> listSkus(@RequestBody List<Long> skuIds) {
        return Result.ok(productService.listSkus(skuIds));
    }
}
