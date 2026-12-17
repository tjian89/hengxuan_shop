package com.mall.api.dto;

import java.math.BigDecimal;

/** 收银台参数。生产环境应替换为渠道下单返回的支付串（支付宝 form / 微信 prepay_id）。 */
public record PayInfoDTO(String paymentNo, String orderNo, BigDecimal amount, String payUrl) {
}
