package com.mall.order.controller;

import com.mall.api.dto.OrderBriefDTO;
import com.mall.common.result.Result;
import com.mall.order.service.OrderService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 内网接口：支付服务查询订单、回写支付结果；关单供运维/MQ 消费补偿调用。
 */
@RestController
@RequestMapping("/internal/orders")
public class InternalOrderController {

    private final OrderService orderService;

    public InternalOrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    @GetMapping("/{orderNo}")
    public Result<OrderBriefDTO> brief(@PathVariable("orderNo") String orderNo) {
        return Result.ok(orderService.brief(orderNo));
    }

    @PostMapping("/{orderNo}/paid")
    public Result<Void> markPaid(@PathVariable("orderNo") String orderNo,
                                 @RequestParam("tradeNo") String tradeNo) {
        orderService.markPaid(orderNo, tradeNo);
        return Result.ok();
    }

    @PostMapping("/{orderNo}/close")
    public Result<Void> close(@PathVariable("orderNo") String orderNo) {
        orderService.closeExpired(orderNo);
        return Result.ok();
    }
}
