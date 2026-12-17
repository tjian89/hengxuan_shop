package com.mall.product.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.api.dto.SkuDTO;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.common.result.PageResult;
import com.mall.product.dto.SpuDetailVO;
import com.mall.product.dto.SpuVO;
import com.mall.product.dto.SkuVO;
import com.mall.product.entity.Sku;
import com.mall.product.entity.Spu;
import com.mall.product.mapper.SkuMapper;
import com.mall.product.mapper.SpuMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商品读服务。Cache-Aside：
 * - 空值缓存 60s 防穿透；
 * - TTL 随机抖动防同一时刻大面积失效（雪崩）；
 * - 写路径（后台管理）应删除缓存而非更新缓存，遵循先更库后删缓存。
 */
@Service
public class ProductService {

    private static final Logger log = LoggerFactory.getLogger(ProductService.class);
    private static final String DETAIL_KEY = "mall:product:spu:";
    private static final String NULL_PLACEHOLDER = "__NULL__";

    private final SpuMapper spuMapper;
    private final SkuMapper skuMapper;
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    public ProductService(SpuMapper spuMapper, SkuMapper skuMapper,
                          StringRedisTemplate redis, ObjectMapper objectMapper) {
        this.spuMapper = spuMapper;
        this.skuMapper = skuMapper;
        this.redis = redis;
        this.objectMapper = objectMapper;
    }

    public SpuDetailVO detail(Long spuId) {
        String key = DETAIL_KEY + spuId;
        String cached = redis.opsForValue().get(key);
        if (cached != null) {
            if (NULL_PLACEHOLDER.equals(cached)) {
                throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
            }
            try {
                return objectMapper.readValue(cached, SpuDetailVO.class);
            } catch (JsonProcessingException e) {
                log.warn("[product] 缓存反序列化失败，回源 key={}", key);
                redis.delete(key);
            }
        }

        Spu spu = spuMapper.selectById(spuId);
        if (spu == null || spu.getStatus() == null || spu.getStatus() != 1) {
            redis.opsForValue().set(key, NULL_PLACEHOLDER, Duration.ofSeconds(60));
            throw new BizException(ErrorCode.PRODUCT_NOT_FOUND);
        }
        List<Sku> skus = skuMapper.selectList(Wrappers.<Sku>lambdaQuery()
                .eq(Sku::getSpuId, spuId).eq(Sku::getStatus, 1).orderByAsc(Sku::getPrice));
        SpuDetailVO detail = new SpuDetailVO(
                new SpuVO(spu.getId(), spu.getCategoryId(), spu.getName(), spu.getSubtitle(),
                        spu.getBrand(), spu.getMainImage()),
                skus.stream().map(s -> new SkuVO(s.getId(), s.getSpuId(), s.getTitle(), s.getImage(),
                        s.getPrice(), s.getSpecs())).toList());
        try {
            Duration ttl = Duration.ofMinutes(30).plusSeconds(ThreadLocalRandom.current().nextInt(600));
            redis.opsForValue().set(key, objectMapper.writeValueAsString(detail), ttl);
        } catch (JsonProcessingException e) {
            log.warn("[product] 缓存写入失败 spuId={}", spuId);
        }
        return detail;
    }

    public PageResult<SpuVO> page(long current, long size, Long categoryId) {
        long safeSize = Math.min(Math.max(size, 1), 50);
        Page<Spu> page = spuMapper.selectPage(new Page<>(Math.max(current, 1), safeSize),
                Wrappers.<Spu>lambdaQuery()
                        .eq(Spu::getStatus, 1)
                        .eq(categoryId != null, Spu::getCategoryId, categoryId)
                        .orderByDesc(Spu::getId));
        List<SpuVO> records = page.getRecords().stream()
                .map(s -> new SpuVO(s.getId(), s.getCategoryId(), s.getName(), s.getSubtitle(),
                        s.getBrand(), s.getMainImage()))
                .toList();
        return PageResult.of(records, page.getTotal(), page.getCurrent(), page.getSize());
    }

    /** 订单/购物车取价格快照：只返回上架 SKU，缺失项由调用方判定为失效商品。 */
    public List<SkuDTO> listSkus(Collection<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = skuIds.stream().distinct().limit(200).toList();
        List<Sku> skus = skuMapper.selectList(Wrappers.<Sku>lambdaQuery()
                .in(Sku::getId, ids).eq(Sku::getStatus, 1));
        if (skus.isEmpty()) {
            return List.of();
        }
        Map<Long, Spu> spuMap = spuMapper.selectBatchIds(
                        skus.stream().map(Sku::getSpuId).distinct().toList()).stream()
                .collect(Collectors.toMap(Spu::getId, Function.identity()));
        return skus.stream().map(sku -> {
            Spu spu = spuMap.get(sku.getSpuId());
            return new SkuDTO(sku.getId(), sku.getSpuId(),
                    spu == null ? null : spu.getName(), sku.getTitle(), sku.getImage(),
                    sku.getPrice(), sku.getStatus());
        }).toList();
    }
}
