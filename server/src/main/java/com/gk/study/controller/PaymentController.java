package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.payment.PaymentNotification;
import com.gk.study.payment.PaymentProvider;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.PaymentService;
import com.gk.study.service.UserService;
import com.gk.study.utils.JsonUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/payment")
public class PaymentController {

    private static final Logger logger = LoggerFactory.getLogger(PaymentController.class);

    @Autowired
    private PaymentService paymentService;

    @Autowired
    private UserService userService;

    @Autowired
    private List<PaymentProvider> providers;

    @GetMapping("/channels")
    public APIResponse channels() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (PaymentProvider provider : providers) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("code", provider.code());
            row.put("enabled", provider.enabled());
            row.put("name", providerName(provider.code()));
            result.add(row);
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", result);
    }

    @Access(level = AccessLevel.LOGIN)
    @PostMapping(value = "/create", produces = MediaType.APPLICATION_JSON_VALUE)
    public APIResponse create(@RequestParam String orderNumber,
                              @RequestParam String provider,
                              HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        try {
            return new APIResponse(ResponeCode.SUCCESS, "支付单创建成功",
                    paymentService.createPayment(user.getId(), orderNumber, provider));
        } catch (IllegalArgumentException | IllegalStateException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @Access(level = AccessLevel.LOGIN)
    @GetMapping("/status")
    public APIResponse status(@RequestParam String paymentNo, HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("TOKEN"));
        if (user == null) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
        }
        try {
            return new APIResponse(ResponeCode.SUCCESS, "查询成功",
                    paymentService.getPayment(user.getId(), paymentNo));
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    @PostMapping(value = "/callback/{provider}", produces = MediaType.TEXT_PLAIN_VALUE)
    public String callback(@PathVariable String provider,
                           @RequestBody(required = false) String body,
                           @RequestParam Map<String, String> params,
                           HttpServletRequest request) {
        try {
            PaymentNotification notification = paymentService.handleCallback(
                    provider, params, copyHeaders(request), body == null ? "" : body);
            if ("ALIPAY".equalsIgnoreCase(provider)) {
                return "success";
            }
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("code", "SUCCESS");
            response.put("message", notification.isSuccess() ? "成功" : "已接收");
            return JsonUtils.toJsonString(response);
        } catch (Exception e) {
            logger.warn("支付回调处理失败 provider={}", provider, e);
            if ("ALIPAY".equalsIgnoreCase(provider)) {
                return "failure";
            }
            Map<String, Object> response = new LinkedHashMap<>();
            response.put("code", "FAIL");
            response.put("message", "支付回调处理失败");
            return JsonUtils.toJsonString(response);
        }
    }

    private HttpHeaders copyHeaders(HttpServletRequest request) {
        HttpHeaders headers = new HttpHeaders();
        Enumeration<String> names = request.getHeaderNames();
        while (names != null && names.hasMoreElements()) {
            String name = names.nextElement();
            Enumeration<String> values = request.getHeaders(name);
            while (values != null && values.hasMoreElements()) {
                headers.add(name, values.nextElement());
            }
        }
        return headers;
    }

    private String providerName(String code) {
        if ("WECHAT".equals(code)) {
            return "微信支付";
        }
        if ("ALIPAY".equals(code)) {
            return "支付宝";
        }
        return "沙箱支付";
    }
}
