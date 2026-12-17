package com.mall.order.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record OrderVO(String orderNo, BigDecimal payAmount, LocalDateTime expireTime, String status) {
}
