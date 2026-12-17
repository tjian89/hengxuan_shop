package com.mall.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.math.BigDecimal;

/**
 * 订单业务参数。运费规则做成配置，便于运营调整而无需发版。
 */
@ConfigurationProperties(prefix = "mall.order")
public record OrderProperties(
        Integer payTimeoutMinutes,
        BigDecimal freeFreightThreshold,
        BigDecimal freightAmount) {

    public OrderProperties {
        payTimeoutMinutes = payTimeoutMinutes == null ? 30 : payTimeoutMinutes;
        freeFreightThreshold = freeFreightThreshold == null ? new BigDecimal("99.00") : freeFreightThreshold;
        freightAmount = freightAmount == null ? new BigDecimal("10.00") : freightAmount;
    }
}
