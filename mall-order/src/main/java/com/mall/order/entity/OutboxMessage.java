package com.mall.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 本地消息表（Outbox）：业务数据与事件在同一本地事务提交，保证"订单已落库但事件丢失"不会发生。
 * 由 OutboxRelay 异步投递到 MQ，失败按指数退避重试。
 */
@Data
@TableName("t_outbox_message")
public class OutboxMessage {

    public static final String STATUS_NEW = "NEW";
    public static final String STATUS_SENT = "SENT";

    @TableId(type = IdType.ASSIGN_ID)
    private Long id;

    private String topic;
    private String bizKey;
    private String payload;
    private String status;
    private Integer retryCount;
    private LocalDateTime nextRetryAt;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
