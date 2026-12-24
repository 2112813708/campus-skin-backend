package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.Order;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.OrderService;
import com.gk.study.service.OrderLogisticsService;
import com.gk.study.service.UserBehaviorService;
import com.gk.study.service.UserService;
import com.gk.study.utils.DataScopeUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.servlet.http.HttpServletRequest;

@RestController
@RequestMapping("/order")
public class OrderController {

    private final static Logger logger = LoggerFactory.getLogger(OrderController.class);

    @Autowired
    OrderService service;

    @Autowired
    UserService userService;

    @Autowired
    UserBehaviorService userBehaviorService;

    @Autowired
    OrderLogisticsService orderLogisticsService;

    @Value("${payment.sandbox.enabled:false}")
    private boolean sandboxPaymentEnabled;

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/list", method = RequestMethod.GET)
    public APIResponse list(HttpServletRequest request){
        List<Order> list = service.getOrderList(
                DataScopeUtils.getScope(request).name(),
                DataScopeUtils.getOperatorId(request));
        for (Order order : list) {
            order.setLogisticsEvents(orderLogisticsService.listByOrder(order.getId()));
        }

        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    // 用户订单
    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/userOrderList", method = RequestMethod.GET)
    public APIResponse userOrderList(String userId, String status, HttpServletRequest request){
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        List<Order> list =  service.getUserOrderList(user.getId(), status);
        for (Order order : list) {
            order.setLogisticsEvents(orderLogisticsService.listByOrder(order.getId()));
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", list);
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/create", method = RequestMethod.POST)
    @Transactional
    public APIResponse create(Order order,
                              @RequestParam(required = false) Long userCouponId,
                              @RequestParam(required = false) String idempotencyKey,
                              @RequestParam(required = false) String recommendRequestId,
                              @RequestParam(required = false) String channelCode,
                              HttpServletRequest request) throws IOException {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.FAIL, "未登录");
        }
        order.setUserId(user.getId());
        order.setIdempotencyKey(idempotencyKey);
        order.setRecommendRequestId(recommendRequestId);
        order.setChannelCode(channelCode == null || channelCode.trim().isEmpty()
                ? "DIRECT" : channelCode.trim().toUpperCase());
        Long orderId = service.createOrderAndGetId(order, userCouponId);
        Map<String, Object> result = new HashMap<>();
        result.put("orderId", orderId);
        result.put("price", order.getPrice());
        result.put("promotionDiscount", order.getPromotionDiscount());
        userBehaviorService.record(parseLong(user.getId()), null, "order_create",
                parseLong(order.getThingId()), "CHECKOUT", "WEB", "orderId=" + orderId);
        orderLogisticsService.recordEvent(orderId, "CREATED", "订单已创建，等待付款", null);
        return new APIResponse(ResponeCode.SUCCESS, "创建成功", result);
    }
    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/payOrder", method = RequestMethod.POST)
    @Transactional
    public APIResponse payOrder(Order order, HttpServletRequest request) throws IOException {
        if (!sandboxPaymentEnabled) {
            return new APIResponse(ResponeCode.FAIL, "请通过微信支付或支付宝完成付款");
        }
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Order dbOrder = service.getOrderByOrderNumber(order.getOrderNumber());
        if (user == null || dbOrder == null || !user.getId().equals(dbOrder.getUserId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        if (!"1".equals(dbOrder.getStatus())) {
            return new APIResponse(ResponeCode.FAIL, "该订单当前不可支付");
        }
        service.payOrder(order);
        userBehaviorService.record(parseLong(user.getId()), null, "pay",
                parseLong(dbOrder.getThingId()), "PAYMENT", "WEB",
                "orderNumber=" + order.getOrderNumber());
        return new APIResponse(ResponeCode.SUCCESS, "支付成功");
    }


    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/delete", method = RequestMethod.POST)
    @Transactional(rollbackFor = Exception.class)
    public APIResponse delete(@RequestParam("ids") String ids){
        if (ids == null || ids.trim().isEmpty()) {
            return new APIResponse(ResponeCode.FAIL, "请选择要删除的订单");
        }
        System.out.println("ids===" + ids);
        // 批量删除
        String[] arr = ids.split(",");
        for (String id : arr) {
            if (!id.trim().isEmpty()) {
                service.deleteOrder(id.trim());
            }
        }
        return new APIResponse(ResponeCode.SUCCESS, "删除成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/update", method = RequestMethod.POST)
    @Transactional
    public APIResponse update(Order order, HttpServletRequest request) throws IOException {
        claimOrder(order.getId(), request);
        service.updateOrder(order);
        return new APIResponse(ResponeCode.SUCCESS, "更新成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/cancelOrder", method = RequestMethod.POST)
    @Transactional
    public APIResponse cancelOrder(Long id) throws IOException {
        service.advanceOrder(id, "7");
        return new APIResponse(ResponeCode.SUCCESS, "取消成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/cancelUserOrder", method = RequestMethod.POST)
    @Transactional
    public APIResponse cancelUserOrder(Long id, HttpServletRequest request) throws IOException {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Order dbOrder = service.getOrderById(id);
        if (user == null || dbOrder == null || !user.getId().equals(dbOrder.getUserId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        service.advanceOrder(id, "7");
        return new APIResponse(ResponeCode.SUCCESS, "取消成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/cancelByOrderNumber", method = RequestMethod.POST)
    @Transactional
    public APIResponse cancelByOrderNumber(String orderNumber, HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Order dbOrder = service.getOrderByOrderNumber(orderNumber);
        if (user == null || dbOrder == null || !user.getId().equals(dbOrder.getUserId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        if (!"1".equals(dbOrder.getStatus())) {
            return new APIResponse(ResponeCode.FAIL, "当前订单不可取消");
        }
        service.advanceOrder(dbOrder.getId(), "7");
        orderLogisticsService.recordEvent(dbOrder.getId(), "CANCELLED",
                "用户取消订单", parseLong(user.getId()));
        return new APIResponse(ResponeCode.SUCCESS, "取消成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/advanceStatus", method = RequestMethod.POST)
    @Transactional
    public APIResponse advanceStatus(Long id, String targetStatus, HttpServletRequest request) {
        service.advanceOrder(id, targetStatus);
        claimOrder(id, request);
        orderLogisticsService.recordEvent(id, "STATUS_CHANGED",
                "订单状态更新为" + targetStatus,
                parseLong(DataScopeUtils.getOperatorId(request)));
        return new APIResponse(ResponeCode.SUCCESS, "订单状态更新成功");
    }

    @Access(level = AccessLevel.LOGIN)
    @RequestMapping(value = "/advanceUserStatus", method = RequestMethod.POST)
    @Transactional
    public APIResponse advanceUserStatus(Long id, String targetStatus, HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        Order dbOrder = service.getOrderById(id);
        if (user == null || dbOrder == null || !user.getId().equals(dbOrder.getUserId())) {
            return new APIResponse(ResponeCode.FAIL, "非法操作");
        }
        if (!"5".equals(targetStatus) && !"8".equals(targetStatus)) {
            return new APIResponse(ResponeCode.FAIL, "不支持的用户操作");
        }
        service.advanceOrder(id, targetStatus);
        if ("5".equals(targetStatus)) {
            orderLogisticsService.markReceived(id);
        }
        return new APIResponse(ResponeCode.SUCCESS, "订单状态更新成功");
    }

    @Access(level = AccessLevel.ADMIN)
    @RequestMapping(value = "/ship", method = RequestMethod.POST)
    @Transactional
    public APIResponse ship(Long id, String logisticsCompany, String trackingNo,
                            HttpServletRequest request) {
        try {
            orderLogisticsService.ship(id, logisticsCompany, trackingNo,
                    parseLong(DataScopeUtils.getOperatorId(request)));
            return new APIResponse(ResponeCode.SUCCESS, "发货成功");
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    private void claimOrder(Long orderId, HttpServletRequest request) {
        String operatorId = DataScopeUtils.getOperatorId(request);
        if (orderId == null || operatorId == null || !operatorId.matches("\\d+")) {
            return;
        }
        Order current = service.getOrderById(orderId);
        if (current == null || current.getOwnerAdminId() != null) {
            return;
        }
        Order owner = new Order();
        owner.setId(orderId);
        owner.setOwnerAdminId(Long.parseLong(operatorId));
        service.updateOrder(owner);
    }

    private Long parseLong(String value) {
        try {
            return Long.parseLong(value);
        } catch (Exception e) {
            return null;
        }
    }

}
