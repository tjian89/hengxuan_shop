package com.mall.api.client;

import com.mall.api.dto.OrderBriefDTO;
import com.mall.common.result.Result;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * 订单域契约，供支付服务校验订单与回写支付结果。
 */
@FeignClient(name = "mall-order", path = "/internal/orders", contextId = "orderApi")
public interface OrderApi {

    @GetMapping("/{orderNo}")
    Result<OrderBriefDTO> get(@PathVariable("orderNo") String orderNo);

    @PostMapping("/{orderNo}/paid")
    Result<Void> markPaid(@PathVariable("orderNo") String orderNo,
                          @RequestParam("tradeNo") String tradeNo);
}
