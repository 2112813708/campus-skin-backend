package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.service.AuthTokenService;
import com.gk.study.service.AdminPermissionService;
import com.gk.study.utils.AuthCookieUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.HashMap;
import java.util.Map;

/**
 * 认证续期与退出接口。
 */
@RestController
@RequestMapping("/auth")
public class AuthController {

    @Autowired
    private AuthTokenService authTokenService;

    @Autowired
    private AdminPermissionService adminPermissionService;

    @Value("${auth.cookie.secure:false}")
    private boolean cookieSecure;

    @Value("${auth.refresh-token-days:7}")
    private int refreshTokenDays;

    @PostMapping("/refresh")
    public APIResponse refresh(@RequestParam(value = "type", defaultValue = "user") String type,
                               HttpServletRequest request,
                               HttpServletResponse response) {
        String refreshToken = AuthCookieUtils.readRefreshToken(request, type);
        User user = authTokenService.validateRefreshToken(refreshToken, type);
        if (user == null) {
            AuthCookieUtils.clearRefreshCookie(response, type, cookieSecure);
            return new APIResponse(ResponeCode.UNAUTHORIZED, "登录已过期，请重新登录");
        }

        String accessToken = authTokenService.issueAccessToken(user, request);
        String newRefreshToken = authTokenService.issueRefreshToken(user, request);
        AuthCookieUtils.addRefreshCookie(response, type, newRefreshToken, cookieSecure, refreshTokenDays);

        Map<String, Object> data = new HashMap<>();
        data.put("id", user.getId());
        data.put("username", user.getUsername());
        data.put("nickname", user.getNickname());
        data.put("role", user.getRole());
        data.put("adminRole", user.getAdminRole());
        data.put("dataScope", user.getDataScope());
        data.put("permissions", adminPermissionService.getPermissions(user.getAdminRole()));
        data.put("token", accessToken);
        return new APIResponse(ResponeCode.SUCCESS, "续期成功", data);
    }

    @PostMapping("/logout")
    public APIResponse logout(@RequestParam(value = "type", defaultValue = "user") String type,
                              HttpServletRequest request,
                              HttpServletResponse response) {
        String accessToken = "admin".equalsIgnoreCase(type)
                ? request.getHeader("ADMINTOKEN") : request.getHeader("TOKEN");
        authTokenService.revokeAccessToken(accessToken);
        authTokenService.revokeRefreshToken(AuthCookieUtils.readRefreshToken(request, type));
        AuthCookieUtils.clearRefreshCookie(response, type, cookieSecure);
        return new APIResponse(ResponeCode.SUCCESS, "退出成功");
    }
}
