package com.mall.common.security;

/**
 * 当前登录用户。由网关验签后通过请求头透传，服务端拦截器还原。
 */
public record LoginUser(Long userId, String username) {
}
