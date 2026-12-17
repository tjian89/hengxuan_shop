package com.mall.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 订单状态流水，便于排查与对账（谁在什么时间把订单推进到哪个状态）。 */
@Data
@TableName("t_order_status_log")
public class OrderStatusLog {

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String orderNo;
    private String fromStatus;
    private String toStatus;
    private String operator;
    private String reason;
    private LocalDateTime createdAt;
}
