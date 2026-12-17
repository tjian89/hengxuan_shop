package com.mall.api.dto;

/** 登录凭证，仅由认证服务内网调用用户服务校验。 */
public record LoginCredential(String username, String password) {
}
