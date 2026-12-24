package com.gk.study.service;

import com.gk.study.config.RabbitMqConfig;
import com.gk.study.entity.Order;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class OrderEventPublisher {

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Value("${app.mq.enabled:true}")
    private boolean enabled;

    public boolean publishCreated(Order order) {
        Map<String, Object> event = baseOrderEvent(order);
        event.put("expireAt", System.currentTimeMillis() + 30 * 60 * 1000L);
        return send("order.timeout", event);
    }

    public boolean publishPaid(Order order) {
        return send("order.paid", baseOrderEvent(order));
    }

    public boolean publishStatusChanged(Order order, String targetStatus) {
        Map<String, Object> event = baseOrderEvent(order);
        event.put("targetStatus", targetStatus);
        event.put("statusName", statusName(targetStatus));
        return send("order.status", event);
    }

    private Map<String, Object> baseOrderEvent(Order order) {
        Map<String, Object> event = new HashMap<>();
        event.put("orderId", order.getId());
        event.put("userId", order.getUserId());
        event.put("orderNumber", order.getOrderNumber());
        event.put("thingId", order.getThingId());
        event.put("count", order.getCount());
        event.put("price", order.getPrice());
        return event;
    }

    private boolean send(String routingKey, Map<String, Object> event) {
        if (!enabled) {
            return false;
        }
        try {
            rabbitTemplate.convertAndSend(RabbitMqConfig.EXCHANGE, routingKey, event);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    private String statusName(String status) {
        Map<String, String> names = new HashMap<>();
        names.put("2", "已付款");
        names.put("3", "待发货");
        names.put("4", "已发货");
        names.put("5", "已收货");
        names.put("6", "已完成");
        names.put("7", "已取消");
        names.put("8", "退款中");
        names.put("9", "已退款");
        return names.getOrDefault(status, "状态更新");
    }
}
