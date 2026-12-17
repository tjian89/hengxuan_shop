package com.mall.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_order")
public class Order {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String orderNo;
    private Long userId;
    private String status;

    private BigDecimal totalAmount;
    private BigDecimal freightAmount;
    private BigDecimal payAmount;

    private String payType;
    private LocalDateTime payTime;
    private LocalDateTime closeTime;
    private LocalDateTime expireTime;

    private String receiverName;
    private String receiverPhone;
    private String receiverProvince;
    private String receiverCity;
    private String receiverDistrict;
    private String receiverDetail;

    private String remark;
    private String closeReason;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
