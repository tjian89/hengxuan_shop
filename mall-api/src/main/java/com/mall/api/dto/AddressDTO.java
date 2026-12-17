package com.mall.api.dto;

/** 收货地址快照，下单时冗余写入订单，避免用户后续改地址影响历史订单。 */
public record AddressDTO(
        Long id,
        Long userId,
        String receiver,
        String phone,
        String province,
        String city,
        String district,
        String detail) {

    public String fullAddress() {
        return province + city + district + detail;
    }
}
