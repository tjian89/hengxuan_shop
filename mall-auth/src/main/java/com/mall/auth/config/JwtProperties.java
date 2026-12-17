package com.mall.auth.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * JWT 配置。secret 必须与网关保持一致（生产建议由 KMS/配置中心下发并定期轮换）。
 */
@Validated
@ConfigurationProperties(prefix = "mall.jwt")
public record JwtProperties(
        @NotBlank String secret,
        Duration accessTtl,
        Duration refreshTtl) {

    public JwtProperties {
        accessTtl = accessTtl == null ? Duration.ofHours(2) : accessTtl;
        refreshTtl = refreshTtl == null ? Duration.ofDays(7) : refreshTtl;
    }
}
