package com.gk.study.config;

import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.HashMap;
import java.util.Map;

@Configuration
public class RabbitMqConfig {

    public static final String EXCHANGE = "campus.events";
    public static final String DEAD_EXCHANGE = "campus.dead.events";
    public static final String TIMEOUT_QUEUE = "campus.order.timeout.queue";
    public static final String PAID_QUEUE = "campus.order.paid.queue";
    public static final String STATUS_QUEUE = "campus.order.status.queue";
    public static final String TIMEOUT_DEAD_QUEUE = "campus.order.timeout.dlq";
    public static final String PAID_DEAD_QUEUE = "campus.order.paid.dlq";
    public static final String STATUS_DEAD_QUEUE = "campus.order.status.dlq";

    @Bean
    public DirectExchange campusExchange() {
        return new DirectExchange(EXCHANGE, true, false);
    }

    @Bean
    public Queue orderTimeoutQueue() {
        return businessQueue(TIMEOUT_QUEUE, "order.timeout.dead");
    }

    @Bean
    public Queue orderPaidQueue() {
        return businessQueue(PAID_QUEUE, "order.paid.dead");
    }

    @Bean
    public Queue orderStatusQueue() {
        return businessQueue(STATUS_QUEUE, "order.status.dead");
    }

    @Bean
    public DirectExchange campusDeadExchange() {
        return new DirectExchange(DEAD_EXCHANGE, true, false);
    }

    @Bean
    public Queue orderTimeoutDeadQueue() {
        return new Queue(TIMEOUT_DEAD_QUEUE, true);
    }

    @Bean
    public Queue orderPaidDeadQueue() {
        return new Queue(PAID_DEAD_QUEUE, true);
    }

    @Bean
    public Queue orderStatusDeadQueue() {
        return new Queue(STATUS_DEAD_QUEUE, true);
    }

    @Bean
    public Binding timeoutDeadBinding(DirectExchange campusDeadExchange, Queue orderTimeoutDeadQueue) {
        return BindingBuilder.bind(orderTimeoutDeadQueue).to(campusDeadExchange).with("order.timeout.dead");
    }

    @Bean
    public Binding paidDeadBinding(DirectExchange campusDeadExchange, Queue orderPaidDeadQueue) {
        return BindingBuilder.bind(orderPaidDeadQueue).to(campusDeadExchange).with("order.paid.dead");
    }

    @Bean
    public Binding statusDeadBinding(DirectExchange campusDeadExchange, Queue orderStatusDeadQueue) {
        return BindingBuilder.bind(orderStatusDeadQueue).to(campusDeadExchange).with("order.status.dead");
    }

    @Bean
    public Binding timeoutBinding(DirectExchange campusExchange, Queue orderTimeoutQueue) {
        return BindingBuilder.bind(orderTimeoutQueue).to(campusExchange).with("order.timeout");
    }

    @Bean
    public Binding paidBinding(DirectExchange campusExchange, Queue orderPaidQueue) {
        return BindingBuilder.bind(orderPaidQueue).to(campusExchange).with("order.paid");
    }

    @Bean
    public Binding statusBinding(DirectExchange campusExchange, Queue orderStatusQueue) {
        return BindingBuilder.bind(orderStatusQueue).to(campusExchange).with("order.status");
    }

    @Bean
    public Jackson2JsonMessageConverter jackson2JsonMessageConverter() {
        return new Jackson2JsonMessageConverter();
    }

    @Bean
    public RabbitTemplate rabbitTemplate(ConnectionFactory connectionFactory,
                                         Jackson2JsonMessageConverter converter) {
        RabbitTemplate template = new RabbitTemplate(connectionFactory);
        template.setMessageConverter(converter);
        return template;
    }

    @Bean
    public ThreadPoolTaskScheduler orderEventTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(4);
        scheduler.setThreadNamePrefix("order-event-");
        return scheduler;
    }

    private Queue businessQueue(String queueName, String deadRoutingKey) {
        Map<String, Object> args = new HashMap<>();
        args.put("x-dead-letter-exchange", DEAD_EXCHANGE);
        args.put("x-dead-letter-routing-key", deadRoutingKey);
        return new Queue(queueName, true, false, false, args);
    }
}
