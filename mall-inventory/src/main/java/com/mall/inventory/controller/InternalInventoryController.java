package com.mall.inventory.controller;

import com.mall.api.dto.StockChangeRequest;
import com.mall.common.result.Result;
import com.mall.inventory.service.InventoryService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/inventory")
public class InternalInventoryController {

    private final InventoryService inventoryService;

    public InternalInventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @PostMapping("/deduct")
    public Result<Void> deduct(@RequestBody StockChangeRequest request) {
        inventoryService.deduct(request);
        return Result.ok();
    }

    @PostMapping("/release")
    public Result<Void> release(@RequestBody StockChangeRequest request) {
        inventoryService.release(request);
        return Result.ok();
    }

    /** 初始化/补货，后台管理或初始化脚本调用。 */
    @PostMapping("/init")
    public Result<Void> init(@RequestParam("skuId") Long skuId, @RequestParam("quantity") int quantity) {
        inventoryService.init(skuId, quantity);
        return Result.ok();
    }
}
