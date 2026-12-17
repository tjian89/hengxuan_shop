package com.mall.api.dto;

/**
 * 内部鉴权结果。仅在服务内网传输，password 字段不落日志。
 */
public record UserAuthDTO(Long userId, String username, String passwordHash, Integer status) {
}
