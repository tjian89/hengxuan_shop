package com.mall.api.client;

import com.mall.api.dto.StockChangeRequest;
import com.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;

/**
 * 库存域写契约。调用发生在 Seata 全局事务内，库存服务作为 RM 注册分支事务。
 */
@FeignClient(name = "mall-inventory", path = "/internal/inventory", contextId = "inventoryApi")
public interface InventoryApi {

    @PostMapping("/deduct")
    Result<Void> deduct(@RequestBody StockChangeRequest request);

    @PostMapping("/release")
    Result<Void> release(@RequestBody StockChangeRequest request);
}
