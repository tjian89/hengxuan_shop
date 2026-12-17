package com.mall.auth.service;

import com.mall.api.client.UserApi;
import com.mall.api.dto.LoginCredential;
import com.mall.api.dto.UserAuthDTO;
import com.mall.auth.config.JwtProperties;
import com.mall.auth.dto.LoginRequest;
import com.mall.auth.dto.TokenResponse;
import com.mall.common.result.BizException;
import com.mall.common.result.ErrorCode;
import com.mall.common.result.Result;
import com.mall.common.security.JwtUtils;
import feign.FeignException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.UUID;

/**
 * 认证核心：access token 无状态（JWT），refresh token 有状态（Redis，可吊销）。
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final String REFRESH_KEY = "mall:auth:refresh:";

    private final UserApi userApi;
    private final StringRedisTemplate redis;
    private final JwtProperties jwtProperties;

    public AuthService(UserApi userApi, StringRedisTemplate redis, JwtProperties jwtProperties) {
        this.userApi = userApi;
        this.redis = redis;
        this.jwtProperties = jwtProperties;
    }

    public TokenResponse login(LoginRequest request) {
        Result<UserAuthDTO> result;
        try {
            result = userApi.verify(new LoginCredential(request.username(), request.password()));
        } catch (FeignException e) {
            log.error("[login] 用户服务调用失败 status={}", e.status());
            throw new BizException(ErrorCode.REMOTE_CALL_ERROR, "认证服务暂不可用");
        }
        UserAuthDTO user = result.getDataOrThrow();
        return issue(user.userId(), user.username());
    }

    public TokenResponse refresh(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "刷新令牌缺失");
        }
        String key = REFRESH_KEY + refreshToken;
        String cached = redis.opsForValue().get(key);
        if (cached == null) {
            throw new BizException(ErrorCode.UNAUTHORIZED, "刷新令牌已失效，请重新登录");
        }
        // 一次性使用：先删旧 token，防止重放
        redis.delete(key);
        String[] parts = cached.split(":", 2);
        return issue(Long.valueOf(parts[0]), parts.length > 1 ? parts[1] : "");
    }

    public void logout(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            redis.delete(REFRESH_KEY + refreshToken);
        }
    }

    private TokenResponse issue(Long userId, String username) {
        String accessToken = JwtUtils.create(userId, username, jwtProperties.secret(), jwtProperties.accessTtl());
        String refreshToken = UUID.randomUUID().toString().replace("-", "");
        redis.opsForValue().set(REFRESH_KEY + refreshToken, userId + ":" + username,
                jwtProperties.refreshTtl() == null ? Duration.ofDays(7) : jwtProperties.refreshTtl());
        return new TokenResponse(accessToken, refreshToken,
                jwtProperties.accessTtl().toSeconds(), userId, username);
    }
}
