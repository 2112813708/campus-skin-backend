package com.gk.study.service.impl;

import com.gk.study.entity.Order;
import com.gk.study.mapper.OrderMapper;
import com.gk.study.service.OrderLogisticsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Map;

@Service
public class OrderLogisticsServiceImpl implements OrderLogisticsService {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private OrderMapper orderMapper;

    @Override
    public void recordEvent(Long orderId, String eventType, String description, Long operatorId) {
        if (orderId == null) {
            return;
        }
        jdbcTemplate.update(
                "insert into b_order_logistics_event(order_id,event_type,description,operator_id,create_time) " +
                        "values(?,?,?,?,now())",
                orderId, eventType, description, operatorId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void ship(Long orderId, String logisticsCompany, String trackingNo, Long operatorId) {
        if (!StringUtils.hasText(logisticsCompany) || !StringUtils.hasText(trackingNo)) {
            throw new IllegalArgumentException("物流公司和物流单号不能为空");
        }
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            throw new IllegalArgumentException("订单不存在");
        }
        if (!"2".equals(order.getStatus()) && !"3".equals(order.getStatus())) {
            throw new IllegalArgumentException("当前订单状态不可发货");
        }
        jdbcTemplate.update(
                "update b_order set status='4',logistics_company=?,tracking_no=?,shipped_time=now() where id=?",
                logisticsCompany, trackingNo, orderId);
        recordEvent(orderId, "SHIPPED",
                "商品已由" + logisticsCompany + "发出，物流单号：" + trackingNo, operatorId);
    }

    @Override
    public void markReceived(Long orderId) {
        Order order = orderMapper.selectById(orderId);
        if (order == null) {
            return;
        }
        jdbcTemplate.update("update b_order set received_time=now() where id=?", orderId);
        recordEvent(orderId, "RECEIVED", "用户已确认收货", null);
    }

    @Override
    public List<Map<String, Object>> listByOrder(Long orderId) {
        return jdbcTemplate.queryForList(
                "select id,event_type,description,operator_id,create_time " +
                        "from b_order_logistics_event where order_id=? order by id asc",
                orderId);
    }
}
