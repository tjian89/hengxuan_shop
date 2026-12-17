package com.mall.common.security;

import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;

import javax.crypto.SecretKey;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

/**
 * 无状态 JWT 工具。签名密钥由各服务 mall.jwt.secret 配置保持一致。
 * 网关负责验签并把身份下发给下游，业务服务只信任网关注入的 X-User-* 头。
 */
public final class JwtUtils {

    public static final String CLAIM_USERNAME = "username";

    private JwtUtils() {
    }

    public static String create(Long userId, String username, String secret, Duration ttl) {
        Instant now = Instant.now();
        return Jwts.builder()
                .subject(String.valueOf(userId))
                .claim(CLAIM_USERNAME, username)
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plus(ttl)))
                .signWith(key(secret))
                .compact();
    }

    public static Claims parse(String token, String secret) {
        try {
            return Jwts.parser()
                    .verifyWith(key(secret))
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();
        } catch (ExpiredJwtException e) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录已过期，请重新登录");
        } catch (JwtException | IllegalArgumentException e) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "登录凭证无效");
        }
    }

    public static Long userId(Claims claims) {
        return Long.valueOf(claims.getSubject());
    }

    public static String username(Claims claims) {
        return claims.get(CLAIM_USERNAME, String.class);
    }

    /** 去掉 Bearer 前缀，兼容大小写。 */
    public static String resolveBearer(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return null;
        }
        String value = authorization.trim();
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return value.substring(7).trim();
        }
        return value;
    }

    private static SecretKey key(String secret) {
        if (secret == null) {
            throw new IllegalStateException("mall.jwt.secret 未配置");
        }
        byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
        if (bytes.length < 32) {
            throw new IllegalStateException("mall.jwt.secret 长度需不少于 32 字节（HS256）");
        }
        return Keys.hmacShaKeyFor(bytes);
    }
}
