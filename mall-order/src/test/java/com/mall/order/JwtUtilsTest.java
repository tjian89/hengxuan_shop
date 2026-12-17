package com.mall.order;

import com.mall.common.result.BizException;
import com.mall.common.security.JwtUtils;
import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/** 网关与认证服务共用该工具，验证签发/解析与过期行为。 */
class JwtUtilsTest {

    private static final String SECRET = "mall-cloud-jwt-secret-key-please-change-in-prod-2026";

    @Test
    @DisplayName("签发的 token 能正确解析出用户身份")
    void createAndParse() {
        String token = JwtUtils.create(10086L, "alice", SECRET, Duration.ofMinutes(10));
        Claims claims = JwtUtils.parse(token, SECRET);
        assertEquals(10086L, JwtUtils.userId(claims));
        assertEquals("alice", JwtUtils.username(claims));
    }

    @Test
    @DisplayName("过期 token 抛 40100 业务异常")
    void expiredToken() {
        String token = JwtUtils.create(1L, "bob", SECRET, Duration.ofSeconds(-10));
        BizException ex = assertThrows(BizException.class, () -> JwtUtils.parse(token, SECRET));
        assertEquals(40100, ex.getCode());
    }

    @Test
    @DisplayName("密钥不一致（伪造签名）解析失败")
    void wrongSecret() {
        String token = JwtUtils.create(1L, "bob", SECRET, Duration.ofMinutes(5));
        String other = "another-secret-key-with-enough-length-32bytes!!";
        assertThrows(BizException.class, () -> JwtUtils.parse(token, other));
    }
}
