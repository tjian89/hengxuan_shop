package com.mall.order.mq;

/**
 * 领域事件出口。当前默认实现仅打日志，生产替换为 RocketMQ/Kafka 实现即可，
 * 业务代码不感知具体中间件（由 Spring 装配决定）。
 */
public interface DomainEventPublisher {

    void publish(String topic, String payload);
}
