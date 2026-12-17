package com.mall.cart.controller;

import com.mall.cart.dto.CartItemRequest;
import com.mall.cart.dto.CartVO;
import com.mall.cart.service.CartService;
import com.mall.common.result.Result;
import com.mall.common.security.UserContext;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/cart")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public Result<CartVO> list() {
        return Result.ok(cartService.list(UserContext.requireUserId()));
    }

    @PostMapping("/items")
    public Result<Void> add(@Valid @RequestBody CartItemRequest request) {
        cartService.add(UserContext.requireUserId(), request);
        return Result.ok();
    }

    @PutMapping("/items/{skuId}")
    public Result<Void> update(@PathVariable("skuId") Long skuId, @Valid @RequestBody CartItemRequest request) {
        cartService.updateQuantity(UserContext.requireUserId(),
                new CartItemRequest(skuId, request.quantity()));
        return Result.ok();
    }

    @DeleteMapping("/items/{skuId}")
    public Result<Void> remove(@PathVariable("skuId") Long skuId) {
        cartService.remove(UserContext.requireUserId(), skuId);
        return Result.ok();
    }

    @DeleteMapping
    public Result<Void> clear() {
        cartService.clear(UserContext.requireUserId());
        return Result.ok();
    }
}
