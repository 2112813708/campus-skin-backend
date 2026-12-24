package com.gk.study.interceptor;

import com.google.gson.Gson;
import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.OpLog;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.OpLogService;
import com.gk.study.service.AdminPermissionService;
import com.gk.study.service.UserService;
import com.gk.study.utils.IpUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.handler.HandlerInterceptorAdapter;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.lang.reflect.Method;
import java.text.SimpleDateFormat;
import java.util.Date;

/**
 * 该拦截器有两个用途：1.拦截request记录log 2.接口验权
 */
@Component
public class AccessInterceptor extends HandlerInterceptorAdapter {

    private Logger logger = LoggerFactory.getLogger(AccessInterceptor.class);

    private static OpLogService service;

    private static UserService userService;

    private static AdminPermissionService adminPermissionService;

    @Value("${app.cors.allowed-origin-patterns:http://localhost:[*],http://127.0.0.1:[*]}")
    private String allowedOriginPatterns;

    @Autowired
    public void setOpLogService( OpLogService service) {
        // 为解决先@Component 后@Autowired失效的方案
        AccessInterceptor.service = service;
    }

    @Autowired
    public void setUserService( UserService userService) {
        // 为解决先@Component 后@Autowired失效的方案
        AccessInterceptor.userService = userService;
    }

    @Autowired
    public void setAdminPermissionService(AdminPermissionService adminPermissionService) {
        AccessInterceptor.adminPermissionService = adminPermissionService;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws Exception {

        request.setAttribute("_startTime", System.currentTimeMillis());

        //**********************验权代码*************************
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        HandlerMethod handlerMethod = (HandlerMethod) handler;
        Method method = handlerMethod.getMethod();
        Access access = method.getAnnotation(Access.class);
        if (access == null) {
            // 如果注解为null, 说明不需要拦截, 直接放过
            return true;
        }

        // 管理员
        if(access.level().getCode() == AccessLevel.ADMIN.getCode()) {
            String token = request.getHeader("ADMINTOKEN");
            logger.info("admin access check");
            User user = userService.getUserByToken(token);
            if(user != null && user.getRole().equals(String.valueOf(User.AdminUser))){
                request.setAttribute("_adminUser", user);
                request.setAttribute("_adminUserId", user.getId());
                request.setAttribute("_adminDataScope",
                        user.getDataScope() == null ? "ALL" : user.getDataScope());
                String requiredRole = requiredAdminRole(request.getRequestURI());
                String requiredPermission = requiredPermission(request.getRequestURI(), request.getMethod());
                boolean roleAllowed = requiredRole == null || "SUPER".equalsIgnoreCase(user.getAdminRole())
                        || requiredRole.equalsIgnoreCase(user.getAdminRole());
                if (roleAllowed && (requiredPermission == null
                        || adminPermissionService.hasPermission(user, requiredPermission))) {
                    return true;
                }
                APIResponse apiResponse = new APIResponse(ResponeCode.UNAUTHORIZED, "当前管理员没有该操作权限");
                writeResponse(request, response, apiResponse);
                return false;
            }else {
                APIResponse apiResponse = new APIResponse(ResponeCode.UNAUTHORIZED, "无操作权限");
                writeResponse(request, response, apiResponse);
                return false;
            }
        }

        // 用户
        if(access.level().getCode() == AccessLevel.LOGIN.getCode()) {
            String token = request.getHeader("TOKEN");
            logger.info("user access check");
            User user = userService.getUserByToken(token);
            if(user != null && user.getRole().equals(String.valueOf(User.NormalUser))){
                return true;
            }else {
                APIResponse apiResponse = new APIResponse(ResponeCode.UNAUTHORIZED, "未登录");
                writeResponse(request, response, apiResponse);
                return false;
            }
        }

        return true;
    }

    private String requiredAdminRole(String uri) {
        if (uri == null) {
            return null;
        }
        if (uri.startsWith("/api/order") || uri.startsWith("/api/after-sale")) {
            return "ORDER";
        }
        if (uri.startsWith("/api/thing") || uri.startsWith("/api/classification")
                || uri.startsWith("/api/tag") || uri.startsWith("/api/supply")) {
            return "PRODUCT";
        }
        if (uri.startsWith("/api/coupon") || uri.startsWith("/api/banner") || uri.startsWith("/api/notice") || uri.startsWith("/api/ad")) {
            return "OPERATION";
        }
        if (uri.startsWith("/api/appointment") || uri.startsWith("/api/technician") || uri.startsWith("/api/studio")) {
            return "APPOINTMENT";
        }
        if (uri.startsWith("/api/user/list") || uri.startsWith("/api/user/create") || uri.startsWith("/api/user/delete")) {
            return "USER";
        }
        if (uri.startsWith("/api/overview")) {
            return "ANALYST";
        }
        if (uri.startsWith("/api/analytics")) {
            return "ANALYST";
        }
        if (uri.startsWith("/api/finance")) {
            return "FINANCE";
        }
        if (uri.startsWith("/api/opLog") || uri.startsWith("/api/errorLog") || uri.startsWith("/api/sysInfo")) {
            return "SYSTEM";
        }
        return null;
    }

    private String requiredPermission(String uri, String method) {
        if (uri == null) {
            return null;
        }
        String action = permissionAction(method, uri);
        if (uri.startsWith("/api/overview")) {
            return "overview:view";
        }
        if (uri.startsWith("/api/analytics")) {
            return "overview:view";
        }
        if (uri.startsWith("/api/finance")) {
            if (uri.startsWith("/api/finance/export")) {
                return "finance:export";
            }
            if (uri.startsWith("/api/finance/settle")) {
                return "finance:settle";
            }
            return "finance:view";
        }
        if (uri.startsWith("/api/order") || uri.startsWith("/api/after-sale")) {
            if (uri.startsWith("/api/after-sale/review")) {
                return "order:refund";
            }
            return "order:" + action;
        }
        if (uri.startsWith("/api/thing") || uri.startsWith("/api/classification")
                || uri.startsWith("/api/tag") || uri.startsWith("/api/comment")
                || uri.startsWith("/api/supply")) {
            return "product:" + action;
        }
        if (uri.startsWith("/api/coupon") || uri.startsWith("/api/banner")
                || uri.startsWith("/api/notice") || uri.startsWith("/api/ad")
                || uri.startsWith("/api/promotion")) {
            return "operation:" + action;
        }
        if (uri.startsWith("/api/appointment") || uri.startsWith("/api/technician")
                || uri.startsWith("/api/studio")) {
            return "appointment:" + action;
        }
        if (uri.startsWith("/api/user")) {
            if (uri.startsWith("/api/user/adminResetPassword")) {
                return "user:update";
            }
            return "user:" + action;
        }
        if (uri.startsWith("/api/opLog") || uri.startsWith("/api/errorLog")
                || uri.startsWith("/api/sysInfo") || uri.startsWith("/api/permission")) {
            return "system:" + action;
        }
        return null;
    }

    private String permissionAction(String method, String uri) {
        if ("GET".equalsIgnoreCase(method)) {
            return "view";
        }
        if (uri.contains("/delete")) {
            return "delete";
        }
        if (uri.contains("/create") || uri.contains("/review")) {
            return "manage";
        }
        if (uri.contains("/update") || uri.contains("/advance")) {
            return "update";
        }
        return "manage";
    }

    @Override
    public void postHandle(HttpServletRequest request, HttpServletResponse response, Object handler, ModelAndView modelAndView) throws Exception {

    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) throws Exception {

        //**********************记录log代码*************************
        Long endTime = System.currentTimeMillis();
        Long startTime = (Long) request.getAttribute("_startTime");
        Long diff = (endTime - startTime);

        OpLog opLog = new OpLog();
        opLog.setReIp(IpUtils.getIpAddr(request));
        opLog.setReMethod(request.getMethod());
        opLog.setReUrl(request.getRequestURI());
        opLog.setReUa(request.getHeader(HttpHeaders.USER_AGENT));
        SimpleDateFormat formatter = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS");
        opLog.setReTime(formatter.format(new Date()));
        opLog.setAccessTime(String.valueOf(diff));
        service.createOpLog(opLog);
    }

    public void writeResponse(HttpServletRequest request, HttpServletResponse response, APIResponse apiResponse) throws IOException {
        response.setStatus(200);
        String origin = request.getHeader("Origin");
        if (origin != null && originAllowed(origin)) {
            response.setHeader("Access-Control-Allow-Origin", origin);
            response.setHeader("Access-Control-Allow-Credentials", "true");
            response.setHeader("Vary", "Origin");
        }
        response.setHeader("Cache-Control", "no-cache");
        response.setCharacterEncoding("UTF-8");
        response.setContentType("application/json");
        Gson gson = new Gson();
        String jsonStr = gson.toJson(apiResponse);
        response.getWriter().println(jsonStr);
        response.getWriter().flush();
    }

    private boolean originAllowed(String origin) {
        if (origin == null || origin.trim().isEmpty()) {
            return false;
        }
        AntPathMatcher matcher = new AntPathMatcher();
        for (String pattern : allowedOriginPatterns.split(",")) {
            if (matcher.match(pattern.trim().replace(":[*]", ":*"), origin)) {
                return true;
            }
        }
        return false;
    }
}
