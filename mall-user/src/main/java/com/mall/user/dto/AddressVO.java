package com.mall.user.dto;

public record AddressVO(
        Long id,
        String receiver,
        String phone,
        String province,
        String city,
        String district,
        String detail,
        Boolean isDefault) {
}
