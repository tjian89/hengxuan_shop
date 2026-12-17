package com.mall.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 支付渠道配置。secret 用于回调验签（demo 用 HMAC-SHA256，生产替换为渠道公钥验签）。
 */
@ConfigurationProperties(prefix = "mall.payment")
public record PaymentProperties(String callbackSecret) {

    public PaymentProperties {
        callbackSecret = callbackSecret == null ? "mall-payment-callback-secret" : callbackSecret;
    }
}
