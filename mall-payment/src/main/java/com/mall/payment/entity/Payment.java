package com.mall.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("t_payment")
public class Payment {

    public static final String STATUS_UNPAID = "UNPAID";
    public static final String STATUS_PAID = "PAID";
    public static final String STATUS_CLOSED = "CLOSED";

    public static final int NOTIFY_PENDING = 0;
    public static final int NOTIFY_DONE = 1;

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String paymentNo;
    private String orderNo;
    private Long userId;
    private BigDecimal amount;
    private String channel;
    private String status;
    private String tradeNo;
    /** 0 待通知订单 1 已通知成功，用于回调后订单服务不可用时的补偿 */
    private Integer notifyStatus;
    private LocalDateTime paidAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
