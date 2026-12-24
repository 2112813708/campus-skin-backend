package com.gk.study.controller;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.AfterSale;
import com.gk.study.entity.Order;
import com.gk.study.entity.User;
import com.gk.study.mapper.AfterSaleMapper;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.OrderService;
import com.gk.study.service.UserService;
import com.gk.study.permission.DataScope;
import com.gk.study.utils.DataScopeUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import javax.servlet.http.HttpServletRequest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/after-sale")
public class AfterSaleController {

    @Autowired
    private AfterSaleMapper afterSaleMapper;

    @Autowired
    private OrderService orderService;

    @Autowired
    private UserService userService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Access(level = AccessLevel.LOGIN)
    @PostMapping("/create")
    @Transactional(rollbackFor = Exception.class)
    public APIResponse create(Long orderId, String reason, String description, HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Order order = orderService.getOrderById(orderId);
        if (user == null || order == null || !user.getId().equals(order.getUserId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        if (!"2".equals(order.getStatus()) && !"3".equals(order.getStatus())) {
            return new APIResponse(ResponeCode.FAIL, "当前订单不能申请售后");
        }
        QueryWrapper<AfterSale> activeWrapper = new QueryWrapper<>();
        activeWrapper.eq("order_id", orderId).in("status", "PENDING", "APPROVED");
        if (afterSaleMapper.selectCount(activeWrapper) > 0) {
            return new APIResponse(ResponeCode.FAIL, "该订单已有处理中的售后申请");
        }

        AfterSale afterSale = new AfterSale();
        afterSale.setOrderId(orderId);
        afterSale.setUserId(Long.parseLong(user.getId()));
        afterSale.setType("REFUND");
        afterSale.setReason(reason == null || reason.trim().isEmpty() ? "用户申请退款" : reason.trim());
        afterSale.setDescription(description);
        afterSale.setStatus("PENDING");
        afterSale.setDueTime(LocalDateTime.now().plusHours(24).format(DATE_TIME));
        afterSale.setEscalationLevel(0);
        afterSale.setCreateTime(LocalDateTime.now().format(DATE_TIME));
        afterSale.setUpdateTime(afterSale.getCreateTime());
        afterSaleMapper.insert(afterSale);
        orderService.advanceOrder(orderId, "8");
        return new APIResponse(ResponeCode.SUCCESS, "售后申请已提交");
    }

    @Access(level = AccessLevel.LOGIN)
    @GetMapping("/userList")
    public APIResponse userList(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        QueryWrapper<AfterSale> wrapper = new QueryWrapper<>();
        wrapper.eq("user_id", user.getId()).orderByDesc("create_time");
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", afterSaleMapper.selectList(wrapper));
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/list")
    public APIResponse list(HttpServletRequest request) {
        QueryWrapper<AfterSale> wrapper = new QueryWrapper<>();
        DataScope dataScope = DataScopeUtils.getScope(request);
        String operatorId = DataScopeUtils.getOperatorId(request);
        if (dataScope == DataScope.TODAY) {
            wrapper.ge("create_time", LocalDateTime.now().toLocalDate().atStartOfDay());
        } else if (dataScope == DataScope.SELF) {
            String safeOperatorId = operatorId != null && operatorId.matches("\\d+") ? operatorId : "-1";
            wrapper.inSql("order_id", "select id from b_order where owner_admin_id = " + safeOperatorId);
        }
        wrapper.orderByAsc("status").orderByDesc("create_time");
        List<AfterSale> list = afterSaleMapper.selectList(wrapper);
        for (AfterSale item : list) {
            Order order = orderService.getOrderById(item.getOrderId());
            if (order != null) {
                item.setDescription((item.getDescription() == null ? "" : item.getDescription())
                        + " [订单金额:" + order.getPrice() + "]");
            }
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/review")
    @Transactional(rollbackFor = Exception.class)
    public APIResponse review(Long id, Boolean approved, String remark) {
        AfterSale afterSale = afterSaleMapper.selectById(id);
        if (afterSale == null || !"PENDING".equals(afterSale.getStatus())) {
            return new APIResponse(ResponeCode.FAIL, "工单不存在或已处理");
        }
        afterSale.setStatus(Boolean.TRUE.equals(approved) ? "APPROVED" : "REJECTED");
        afterSale.setReviewRemark(remark);
        afterSale.setUpdateTime(LocalDateTime.now().format(DATE_TIME));
        afterSale.setClosedTime(afterSale.getUpdateTime());
        afterSaleMapper.updateById(afterSale);
        orderService.advanceOrder(afterSale.getOrderId(), Boolean.TRUE.equals(approved) ? "9" : "3");
        return new APIResponse(ResponeCode.SUCCESS, Boolean.TRUE.equals(approved) ? "退款已通过" : "退款已驳回");
    }

    @Scheduled(fixedDelay = 900000L, initialDelay = 60000L)
    public void escalateOverdueTickets() {
        jdbcTemplate.update(
                "update b_after_sale set escalation_level=1,reminder_time=now(),update_time=now() " +
                        "where status='PENDING' and create_time < date_sub(now(), interval 24 hour) " +
                        "and escalation_level < 1");
        jdbcTemplate.update(
                "update b_after_sale set escalation_level=2,reminder_time=now(),update_time=now() " +
                        "where status='PENDING' and create_time < date_sub(now(), interval 48 hour) " +
                        "and escalation_level < 2");
    }
}
