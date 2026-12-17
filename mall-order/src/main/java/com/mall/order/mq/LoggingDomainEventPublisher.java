package com.mall.order.mq;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.stereotype.Component;

/**
 * 本地开发/压测用的兜底实现：只记录日志，不依赖 MQ。
 * 生产接入 RocketMQ 后提供同类型的 RocketMqDomainEventPublisher Bean，本实现自动失效。
 */
@Component
@ConditionalOnMissingBean(name = "rocketMqDomainEventPublisher")
public class LoggingDomainEventPublisher implements DomainEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingDomainEventPublisher.class);

    @Override
    public void publish(String topic, String payload) {
        log.info("[domain-event] topic={} payload={}", topic, payload);
    }
}
