package com.mall.gateway.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.cloud.gateway.filter.GlobalFilter;
import org.springframework.core.Ordered;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * 网关统一鉴权：
 * 1) 剥离客户端伪造的 X-User-* / X-Trace-Id，防止越权；
 * 2) 白名单直接放行；
 * 3) 其余请求校验 JWT，验签通过后把 userId/username 注入下游请求头；
 * 4) 生成/透传 traceId，串起整条调用链日志。
 */
@Component
public class AuthGlobalFilter implements GlobalFilter, Ordered {

    private static final Set<String> WHITE_LIST = Set.of(
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/users/register",
            "/api/payments/callback");

    private static final String USER_ID = "X-User-Id";
    private static final String USER_NAME = "X-User-Name";
    private static final String TRACE_ID = "X-Trace-Id";

    private final byte[] secret;
    private final ObjectMapper objectMapper = new ObjectMapper();

    public AuthGlobalFilter(@Value("${mall.jwt.secret}") String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("mall.jwt.secret 长度需不少于 32 字节");
        }
        this.secret = secret.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, GatewayFilterChain chain) {
        ServerHttpRequest request = exchange.getRequest();
        String path = request.getPath().value();
        String traceId = request.getHeaders().getFirst(TRACE_ID);
        if (traceId == null || traceId.isBlank()) {
            traceId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        }
        final String finalTraceId = traceId;
        exchange.getResponse().getHeaders().set(TRACE_ID, finalTraceId);

        ServerHttpRequest.Builder builder = request.mutate().headers(headers -> {
            headers.remove(USER_ID);
            headers.remove(USER_NAME);
            headers.set(TRACE_ID, finalTraceId);
        });

        if (isWhiteList(path, request.getMethod())) {
            return chain.filter(exchange.mutate().request(builder.build()).build());
        }

        String token = resolveBearer(request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
        if (token == null) {
            return reject(exchange, 40100, "未登录或登录已过期");
        }

        Claims claims;
        try {
            claims = Jwts.parser().verifyWith(Keys.hmacShaKeyFor(secret)).build()
                    .parseSignedClaims(token).getPayload();
        } catch (JwtException | IllegalArgumentException e) {
            return reject(exchange, 40100, "登录凭证无效或已过期");
        }

        builder.header(USER_ID, claims.getSubject());
        String username = claims.get("username", String.class);
        if (username != null && !username.isBlank()) {
            builder.header(USER_NAME, username);
        }
        return chain.filter(exchange.mutate().request(builder.build()).build());
    }

    private boolean isWhiteList(String path, HttpMethod method) {
        if (WHITE_LIST.contains(path)) {
            return true;
        }
        if (path.startsWith("/actuator")) {
            return true;
        }
        // 商品/库存查询允许匿名浏览（详情页、秒杀预热）
        return HttpMethod.GET.equals(method)
                && (path.startsWith("/api/products") || path.startsWith("/api/inventory"));
    }

    private String resolveBearer(String authorization) {
        if (authorization == null || authorization.isBlank()) {
            return null;
        }
        String value = authorization.trim();
        return value.regionMatches(true, 0, "Bearer ", 0, 7) ? value.substring(7).trim() : value;
    }

    private Mono<Void> reject(ServerWebExchange exchange, int code, String message) {
        exchange.getResponse().setStatusCode(HttpStatus.UNAUTHORIZED);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", code);
        body.put("message", message);
        body.put("data", null);
        body.put("traceId", exchange.getResponse().getHeaders().getFirst(TRACE_ID));
        byte[] bytes;
        try {
            bytes = objectMapper.writeValueAsBytes(body);
        } catch (Exception e) {
            bytes = "{\"code\":50000,\"message\":\"gateway error\"}".getBytes(StandardCharsets.UTF_8);
        }
        DataBuffer buffer = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buffer));
    }

    @Override
    public int getOrder() {
        return -100;
    }
}
