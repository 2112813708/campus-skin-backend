package com.gk.study.controller;

import com.gk.study.common.APIResponse;
import com.gk.study.common.ResponeCode;
import com.gk.study.entity.User;
import com.gk.study.permission.Access;
import com.gk.study.permission.AccessLevel;
import com.gk.study.service.AdminPermissionService;
import com.gk.study.service.UserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/permission")
public class AdminPermissionController {

    @Autowired
    private AdminPermissionService permissionService;

    @Autowired
    private UserService userService;

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/list")
    public APIResponse listPermissions(HttpServletRequest request) {
        if (!isSuperAdmin(request)) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "仅超级管理员可管理权限");
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", permissionService.listPermissions());
    }

    @Access(level = AccessLevel.ADMIN)
    @GetMapping("/roles")
    public APIResponse listRoles(HttpServletRequest request) {
        if (!isSuperAdmin(request)) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "仅超级管理员可管理权限");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (String role : permissionService.listRoles()) {
            Map<String, Object> row = new HashMap<>();
            row.put("roleCode", role);
            row.put("permissions", permissionService.listRolePermissions(role));
            result.add(row);
        }
        return new APIResponse(ResponeCode.SUCCESS, "查询成功", result);
    }

    @Access(level = AccessLevel.ADMIN)
    @PostMapping("/role/update")
    public APIResponse updateRolePermissions(@RequestBody Map<String, Object> body,
                                             HttpServletRequest request) {
        if (!isSuperAdmin(request)) {
            return new APIResponse(ResponeCode.UNAUTHORIZED, "仅超级管理员可管理权限");
        }
        String roleCode = body.get("roleCode") == null ? null : String.valueOf(body.get("roleCode"));
        List<String> codes = new ArrayList<>();
        Object rawCodes = body.get("permissionCodes");
        if (rawCodes instanceof List) {
            for (Object item : (List<?>) rawCodes) {
                if (item != null) {
                    codes.add(String.valueOf(item));
                }
            }
        }
        try {
            permissionService.updateRolePermissions(roleCode, codes);
            return new APIResponse(ResponeCode.SUCCESS, "权限已更新");
        } catch (IllegalArgumentException e) {
            return new APIResponse(ResponeCode.FAIL, e.getMessage());
        }
    }

    private boolean isSuperAdmin(HttpServletRequest request) {
        User user = userService.getUserByToken(request.getHeader("ADMINTOKEN"));
        return user != null && "SUPER".equalsIgnoreCase(user.getAdminRole());
    }
}
