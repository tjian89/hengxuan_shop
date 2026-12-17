package com.mall.order.service;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mall.order.entity.OutboxMessage;
import com.mall.order.mapper.OutboxMessageMapper;
import com.mall.order.mq.DomainEventPublisher;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 本地消息表实现（最终一致性）：
 * - append 与业务写入同事务，保证事件不丢；
 * - relay 异步投递，失败按 2^n 秒退避（上限 300s），至少一次投递，消费端需幂等。
 */
@Service
public class OutboxService {

    private static final Logger log = LoggerFactory.getLogger(OutboxService.class);
    private static final int BATCH = 100;

    private final OutboxMessageMapper outboxMapper;
    private final ObjectMapper objectMapper;
    private final DomainEventPublisher publisher;

    public OutboxService(OutboxMessageMapper outboxMapper, ObjectMapper objectMapper,
                         DomainEventPublisher publisher) {
        this.outboxMapper = outboxMapper;
        this.objectMapper = objectMapper;
        this.publisher = publisher;
    }

    public void append(String topic, String bizKey, Object payload) {
        LocalDateTime now = LocalDateTime.now();
        OutboxMessage message = new OutboxMessage();
        message.setTopic(topic);
        message.setBizKey(bizKey);
        message.setPayload(toJson(payload));
        message.setStatus(OutboxMessage.STATUS_NEW);
        message.setRetryCount(0);
        message.setNextRetryAt(now);
        message.setCreatedAt(now);
        message.setUpdatedAt(now);
        outboxMapper.insert(message);
    }

    @Scheduled(fixedDelayString = "${mall.order.outbox-interval-ms:5000}")
    public void relay() {
        List<OutboxMessage> messages = outboxMapper.selectList(Wrappers.<OutboxMessage>lambdaQuery()
                .eq(OutboxMessage::getStatus, OutboxMessage.STATUS_NEW)
                .le(OutboxMessage::getNextRetryAt, LocalDateTime.now())
                .orderByAsc(OutboxMessage::getId)
                .last("limit " + BATCH));
        for (OutboxMessage message : messages) {
            deliver(message);
        }
    }

    private void deliver(OutboxMessage message) {
        try {
            publisher.publish(message.getTopic(), message.getPayload());
            OutboxMessage patch = new OutboxMessage();
            patch.setId(message.getId());
            patch.setStatus(OutboxMessage.STATUS_SENT);
            patch.setUpdatedAt(LocalDateTime.now());
            outboxMapper.updateById(patch);
        } catch (Exception e) {
            int retry = (message.getRetryCount() == null ? 0 : message.getRetryCount()) + 1;
            long delaySeconds = Math.min(300L, 1L << Math.min(retry, 8));
            OutboxMessage patch = new OutboxMessage();
            patch.setId(message.getId());
            patch.setRetryCount(retry);
            patch.setNextRetryAt(LocalDateTime.now().plusSeconds(delaySeconds));
            patch.setUpdatedAt(LocalDateTime.now());
            outboxMapper.updateById(patch);
            log.warn("[outbox] 投递失败 topic={} bizKey={} retry={} delay={}s msg={}",
                    message.getTopic(), message.getBizKey(), retry, delaySeconds, e.getMessage());
        }
    }

    private String toJson(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("事件序列化失败", e);
        }
    }
}
