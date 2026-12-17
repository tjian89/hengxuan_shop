package com.mall.inventory.controller;

import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.common.result.Result;
import com.mall.inventory.dto.StockVO;
import com.mall.inventory.entity.Inventory;
import com.mall.inventory.service.InventoryService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/inventory")
public class InventoryController {

    private final InventoryService inventoryService;

    public InventoryController(InventoryService inventoryService) {
        this.inventoryService = inventoryService;
    }

    @GetMapping("/{skuId}")
    public Result<StockVO> stock(@PathVariable("skuId") Long skuId) {
        Inventory inventory = inventoryService.findBySku(skuId);
        if (inventory == null) {
            throw new BizException(ErrorCode.STOCK_NOT_INITIALIZED);
        }
        return Result.ok(new StockVO(inventory.getSkuId(), inventory.getTotalStock(),
                inventory.getAvailableStock(), inventory.getLockedStock()));
    }
}
