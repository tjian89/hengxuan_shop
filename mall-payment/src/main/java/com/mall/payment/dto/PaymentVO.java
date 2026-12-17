package com.mall.payment.dto;

import java.math.BigDecimal;

public record PaymentVO(
        String paymentNo,
        String orderNo,
        BigDecimal amount,
        String status,
        String tradeNo,
        String payUrl) {
}
