package com.gk.study.service;

import com.gk.study.entity.Order;
import com.gk.study.mapper.OrderMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderEventService {

    private static final Logger log = LoggerFactory.getLogger(OrderEventService.class);

    @Autowired
    private OrderMapper orderMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private CacheService cacheService;

    @Transactional(rollbackFor = Exception.class)
    public void handlePaid(Long orderId) {
        log.info("handlePaid 开始处理订单 {}", orderId);
        Order order = orderMapper.selectById(orderId);
        if (order == null || order.getUserId() == null) {
            return;
        }
        int points = (int) parseAmount(order.getPrice());
        int inserted = 0;
        if (points > 0) {
            inserted = jdbcTemplate.update(
                    "insert ignore into b_points_ledger " +
                            "(user_id, amount, source, source_id, remark, expire_time, create_time) " +
                            "values (?, ?, 'ORDER', ?, ?, date_add(now(), interval 365 day), now())",
                    Long.parseLong(order.getUserId()),
                    points,
                    String.valueOf(order.getId()),
                    "订单消费：" + order.getOrderNumber()
            );
        }
        if (inserted > 0 && order.getThingId() != null) {
            jdbcTemplate.update(
                    "update b_thing set sales_count = sales_count + ? where id = ?",
                    parseCount(order.getCount()),
                    Long.parseLong(order.getThingId())
            );
        }
        updateMemberGrowth(order.getUserId(), points);
        removePurchasedFromCart(order);
        cacheService.evict("member:info:" + order.getUserId());
        cacheService.evict("thing:detail:" + order.getThingId());
        insertNotification(order.getUserId(), "订单支付成功",
                "订单 " + order.getOrderNumber() + " 已支付，等待商家发货。", "ORDER");
    }

    private void updateMemberGrowth(String userId, int growth) {
        if (userId == null || growth <= 0) {
            return;
        }
        jdbcTemplate.update(
                "update b_user set growth_value = growth_value + ?, level_expire_time = date_add(now(), interval 1 year) where id = ?",
                growth, Long.parseLong(userId)
        );
    }

    /**
     * 支付成功后把该商品从购物车移除。
     * 放在服务端做，无论用户从购物车结算还是在订单列表里付款都能清理干净。
     */
    private void removePurchasedFromCart(Order order) {
        if (order.getUserId() == null || order.getThingId() == null) {
            return;
        }
        try {
            long userId = Long.parseLong(order.getUserId());
            long thingId = Long.parseLong(order.getThingId());
            int deleted;
            if (order.getSkuId() != null && order.getSkuId() > 0) {
                deleted = jdbcTemplate.update(
                        "delete from b_cart_item where user_id=? and thing_id=? and (sku_id=? or sku_id is null or sku_id=0)",
                        userId, thingId, order.getSkuId());
            } else {
                deleted = jdbcTemplate.update(
                        "delete from b_cart_item where user_id=? and thing_id=?",
                        userId, thingId);
            }
            log.info("支付后清理购物车 user={} thing={} sku={} 删除行数={}",
                    userId, thingId, order.getSkuId(), deleted);
        } catch (Exception e) {
            log.warn("支付后清理购物车失败 orderId={} : {}", order.getId(), e.getMessage());
        }
    }

    public void handleStatusChanged(Long orderId, String targetStatus) {
        Order order = orderMapper.selectById(orderId);
        if (order == null || order.getUserId() == null) {
            return;
        }
        String title = "订单状态更新";
        String content = "订单 " + order.getOrderNumber() + " 当前状态：" + statusName(targetStatus);
        insertNotification(order.getUserId(), title, content, "ORDER");
    }

    public void insertNotification(String userId, String title, String content, String type) {
        if (userId == null) {
            return;
        }
        jdbcTemplate.update(
                "insert into b_notification (user_id, title, content, type, is_read, create_time) values (?, ?, ?, ?, 0, now())",
                Long.parseLong(userId), title, content, type
        );
    }

    private int parseCount(String count) {
        try {
            return Math.max(1, Integer.parseInt(count));
        } catch (Exception e) {
            return 1;
        }
    }

    private double parseAmount(String amount) {
        try {
            return Double.parseDouble(amount);
        } catch (Exception e) {
            return 0;
        }
    }

    private String statusName(String status) {
        String[] names = {"", "待付款", "已付款", "待发货", "已发货", "已收货", "已完成", "已取消", "退款中", "已退款"};
        try {
            return names[Integer.parseInt(status)];
        } catch (Exception e) {
            return "状态更新";
        }
    }
}
