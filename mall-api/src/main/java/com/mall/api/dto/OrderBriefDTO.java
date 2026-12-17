package com.mall.api.dto;

import java.math.BigDecimal;

/** 订单摘要，供支付服务校验金额与状态。 */
public record OrderBriefDTO(
        String orderNo,
        Long userId,
        BigDecimal payAmount,
        String status,
        Long expireAtMillis) {
}
