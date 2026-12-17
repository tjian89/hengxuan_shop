package com.mall.product.controller;

import com.mall.common.result.PageResult;
import com.mall.common.result.Result;
import com.mall.product.dto.SpuDetailVO;
import com.mall.product.dto.SpuVO;
import com.mall.product.service.ProductService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/products")
public class ProductController {

    private final ProductService productService;

    public ProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/{spuId}")
    public Result<SpuDetailVO> detail(@PathVariable("spuId") Long spuId) {
        return Result.ok(productService.detail(spuId));
    }

    @GetMapping
    public Result<PageResult<SpuVO>> page(@RequestParam(defaultValue = "1") long page,
                                          @RequestParam(defaultValue = "20") long size,
                                          @RequestParam(required = false) Long categoryId) {
        return Result.ok(productService.page(page, size, categoryId));
    }
}
