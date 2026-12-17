package com.mall.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

/**
 * 渠道回调报文。sign = HMAC-SHA256(paymentNo|tradeNo|amount, secret)。
 */
public record CallbackRequest(
        @NotBlank(message = "paymentNo 不能为空") String paymentNo,
        @NotBlank(message = "tradeNo 不能为空") String tradeNo,
        @NotNull(message = "金额不能为空") BigDecimal amount,
        @NotBlank(message = "签名不能为空") String sign) {
}
