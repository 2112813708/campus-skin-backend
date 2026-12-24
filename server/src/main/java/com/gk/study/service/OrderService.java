package com.gk.study.service;


import com.gk.study.entity.Order;

import java.util.List;

public interface OrderService {
    List<Order> getOrderList(String dataScope, String operatorId);
    void createOrder(Order order);
    Long createOrderAndGetId(Order order, Long userCouponId);
    void payOrder(Order order);
    void deleteOrder(String id);

    void updateOrder(Order order);

    List<Order> getUserOrderList(String userId, String status);

    Order getOrderByOrderNumber(String orderNumber);

    Order getOrderById(Long id);

    void markOrderPaid(Long orderId);

    void restoreInventory(Long orderId);

    void advanceOrder(Long orderId, String targetStatus);

    void cancelExpiredOrders();
}
