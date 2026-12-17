package com.mall.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record CreatePaymentRequest(
        @NotBlank(message = "orderNo 不能为空") String orderNo,
        @Pattern(regexp = "^(MOCK|ALIPAY|WECHAT)$", message = "不支持的支付渠道") String channel) {
}
