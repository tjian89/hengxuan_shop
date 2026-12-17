package com.mall.order.controller;

import com.mall.common.result.PageResult;
import com.mall.common.result.Result;
import com.mall.common.security.UserContext;
import com.mall.order.dto.CreateOrderRequest;
import com.mall.order.dto.OrderDetailVO;
import com.mall.order.dto.OrderVO;
import com.mall.order.service.OrderService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/orders")
public class OrderController {

    private final OrderService orderService;

    public OrderController(OrderService orderService) {
        this.orderService = orderService;
    }

    /** 结算页进入时获取一次性提交令牌，防止重复下单。 */
    @GetMapping("/submit-token")
    public Result<String> submitToken() {
        return Result.ok(orderService.newSubmitToken());
    }

    @PostMapping
    public Result<OrderVO> create(@Valid @RequestBody CreateOrderRequest request) {
        return Result.ok(orderService.create(request, UserContext.requireUserId()));
    }

    @GetMapping("/{orderNo}")
    public Result<OrderDetailVO> detail(@PathVariable("orderNo") String orderNo) {
        return Result.ok(orderService.detail(orderNo, UserContext.requireUserId()));
    }

    @PostMapping("/{orderNo}/cancel")
    public Result<Void> cancel(@PathVariable("orderNo") String orderNo,
                               @RequestBody(required = false) Map<String, String> body) {
        String reason = body == null ? null : body.get("reason");
        orderService.cancel(orderNo, UserContext.requireUserId(), reason == null ? "用户取消" : reason);
        return Result.ok();
    }

    @GetMapping
    public Result<PageResult<OrderVO>> page(@RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "10") long size) {
        return Result.ok(orderService.page(UserContext.requireUserId(), page, size));
    }
}
