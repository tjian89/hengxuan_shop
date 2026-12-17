package com.mall.order.task;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.mall.order.entity.Order;
import com.mall.order.enums.OrderStatus;
import com.mall.order.mapper.OrderMapper;
import com.mall.order.service.OrderService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 超时未支付关单。
 * 单实例部署可直接用 @Scheduled；多实例需加分布式锁（Redisson）或改用 XXL-JOB 分片，
 * 本例依赖"状态 CAS + 库存回补幂等"保证重复执行也不会错。
 */
@Component
public class OrderTimeoutScheduler {

    private static final Logger log = LoggerFactory.getLogger(OrderTimeoutScheduler.class);
    private static final int BATCH = 200;

    private final OrderMapper orderMapper;
    private final OrderService orderService;

    public OrderTimeoutScheduler(OrderMapper orderMapper, OrderService orderService) {
        this.orderMapper = orderMapper;
        this.orderService = orderService;
    }

    @Scheduled(fixedDelayString = "${mall.order.timeout-interval-ms:60000}")
    public void closeExpiredOrders() {
        List<Order> expired = orderMapper.selectList(Wrappers.<Order>lambdaQuery()
                .eq(Order::getStatus, OrderStatus.PENDING_PAYMENT.name())
                .lt(Order::getExpireTime, LocalDateTime.now())
                .orderByAsc(Order::getId)
                .last("limit " + BATCH));
        if (expired.isEmpty()) {
            return;
        }
        int closed = 0;
        for (Order order : expired) {
            try {
                orderService.closeExpired(order.getOrderNo());
                closed++;
            } catch (Exception e) {
                log.warn("[order-timeout] 关单失败 orderNo={} msg={}", order.getOrderNo(), e.getMessage());
            }
        }
        log.info("[order-timeout] 扫描 {} 笔，成功关闭 {} 笔", expired.size(), closed);
    }
}
