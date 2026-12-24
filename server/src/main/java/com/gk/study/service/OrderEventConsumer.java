package com.gk.study.service;

import com.gk.study.config.RabbitMqConfig;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

import java.util.Date;
import java.util.Map;

@Component
public class OrderEventConsumer {

    @Autowired
    private OrderEventService eventService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private ThreadPoolTaskScheduler orderEventTaskScheduler;

    @RabbitListener(queues = RabbitMqConfig.TIMEOUT_QUEUE)
    public void handleTimeout(Map<String, Object> event) {
        Long orderId = toLong(event.get("orderId"));
        Long expireAt = toLong(event.get("expireAt"));
        if (orderId == null || expireAt == null) {
            return;
        }
        long delay = Math.max(0, expireAt - System.currentTimeMillis());
        orderEventTaskScheduler.schedule(() -> {
            try {
                orderService.advanceOrder(orderId, "7");
            } catch (Exception ignored) {
            }
        }, new Date(System.currentTimeMillis() + delay));
    }

    @RabbitListener(queues = RabbitMqConfig.PAID_QUEUE)
    public void handlePaid(Map<String, Object> event) {
        Long orderId = toLong(event.get("orderId"));
        if (orderId != null) {
            eventService.handlePaid(orderId);
        }
    }

    @RabbitListener(queues = RabbitMqConfig.STATUS_QUEUE)
    public void handleStatus(Map<String, Object> event) {
        Long orderId = toLong(event.get("orderId"));
        Object targetStatus = event.get("targetStatus");
        if (orderId != null && targetStatus != null) {
            eventService.handleStatusChanged(orderId, String.valueOf(targetStatus));
        }
    }

    private Long toLong(Object value) {
        try {
            return value == null ? null : Long.valueOf(String.valueOf(value));
        } catch (Exception e) {
            return null;
        }
    }
}
