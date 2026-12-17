package com.mall.cart.service;

import com.mall.api.client.ProductApi;
import com.mall.api.dto.SkuDTO;
import com.mall.cart.dto.CartItemRequest;
import com.mall.cart.dto.CartItemVO;
import com.mall.cart.dto.CartVO;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.common.result.Result;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 购物车：Redis Hash（key=cart:{userId}, field=skuId, value=数量）。
 * 选择不落服务端（由前端维护勾选），下单时以提交的 skuId 列表为准并重新校验价格。
 */
@Service
public class CartService {

    private static final Logger log = LoggerFactory.getLogger(CartService.class);
    private static final String CART_KEY = "mall:cart:";
    private static final Duration CART_TTL = Duration.ofDays(30);
    private static final int MAX_QUANTITY = 99;

    private final StringRedisTemplate redis;
    private final ProductApi productApi;

    public CartService(StringRedisTemplate redis, ProductApi productApi) {
        this.redis = redis;
        this.productApi = productApi;
    }

    public void add(Long userId, CartItemRequest request) {
        requireSku(request.skuId());
        String key = CART_KEY + userId;
        Long quantity = redis.opsForHash().increment(key, String.valueOf(request.skuId()), request.quantity());
        if (quantity != null && quantity > MAX_QUANTITY) {
            redis.opsForHash().put(key, String.valueOf(request.skuId()), String.valueOf(MAX_QUANTITY));
        }
        redis.expire(key, CART_TTL);
    }

    public void updateQuantity(Long userId, CartItemRequest request) {
        String key = CART_KEY + userId;
        if (!Boolean.TRUE.equals(redis.opsForHash().hasKey(key, String.valueOf(request.skuId())))) {
            throw new BizException(ErrorCode.NOT_FOUND, "购物车中不存在该商品");
        }
        redis.opsForHash().put(key, String.valueOf(request.skuId()), String.valueOf(request.quantity()));
        redis.expire(key, CART_TTL);
    }

    public void remove(Long userId, Long skuId) {
        redis.opsForHash().delete(CART_KEY + userId, String.valueOf(skuId));
    }

    public void clear(Long userId) {
        redis.delete(CART_KEY + userId);
    }

    public CartVO list(Long userId) {
        Map<Object, Object> entries = redis.opsForHash().entries(CART_KEY + userId);
        if (entries.isEmpty()) {
            return new CartVO(List.of(), BigDecimal.ZERO, 0);
        }
        List<Long> skuIds = entries.keySet().stream().map(k -> Long.valueOf(String.valueOf(k))).toList();
        Map<Long, SkuDTO> skuMap;
        try {
            Result<List<SkuDTO>> result = productApi.listSkus(skuIds);
            skuMap = result.getDataOrThrow().stream()
                    .collect(Collectors.toMap(SkuDTO::skuId, Function.identity()));
        } catch (Exception e) {
            log.error("[cart] 商品服务调用失败", e);
            throw new BizException(ErrorCode.REMOTE_CALL_ERROR, "商品信息加载失败，请稍后重试");
        }

        List<CartItemVO> items = new ArrayList<>(entries.size());
        BigDecimal total = BigDecimal.ZERO;
        int totalQuantity = 0;
        for (Long skuId : skuIds) {
            int quantity = parseInt(entries.get(String.valueOf(skuId)));
            SkuDTO sku = skuMap.get(skuId);
            if (sku == null) {
                items.add(new CartItemVO(skuId, "商品已下架", null, null, quantity, false, BigDecimal.ZERO));
                continue;
            }
            BigDecimal amount = sku.price().multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
            items.add(new CartItemVO(skuId, sku.title(), sku.image(), sku.price(), quantity, true, amount));
            total = total.add(amount);
            totalQuantity += quantity;
        }
        return new CartVO(items, total.setScale(2, RoundingMode.HALF_UP), totalQuantity);
    }

    private SkuDTO requireSku(Long skuId) {
        Result<List<SkuDTO>> result = productApi.listSkus(List.of(skuId));
        List<SkuDTO> skus = result.getDataOrThrow();
        if (skus.isEmpty()) {
            throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        return skus.get(0);
    }

    private int parseInt(Object value) {
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException e) {
            return 1;
        }
    }
}
