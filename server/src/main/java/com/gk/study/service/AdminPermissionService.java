package com.gk.study.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.gk.study.entity.AdminPermission;
import com.gk.study.entity.AdminRolePermission;
import com.gk.study.entity.User;
import com.gk.study.mapper.AdminPermissionMapper;
import com.gk.study.mapper.AdminRolePermissionMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class AdminPermissionService {

    private static final Set<String> BUILT_IN_ROLES = new LinkedHashSet<>(Arrays.asList(
            "SUPER", "ORDER", "PRODUCT", "OPERATION", "APPOINTMENT", "USER", "ANALYST", "FINANCE", "SYSTEM"
    ));

    @Autowired
    private AdminPermissionMapper permissionMapper;

    @Autowired
    private AdminRolePermissionMapper rolePermissionMapper;

    public Set<String> getPermissions(String roleCode) {
        if ("SUPER".equalsIgnoreCase(roleCode)) {
            return Collections.singleton("*");
        }
        if (roleCode == null || roleCode.trim().isEmpty()) {
            return Collections.emptySet();
        }
        QueryWrapper<AdminRolePermission> wrapper = new QueryWrapper<>();
        wrapper.eq("role_code", roleCode.trim().toUpperCase());
        List<AdminRolePermission> rows = rolePermissionMapper.selectList(wrapper);
        Set<String> permissions = new LinkedHashSet<>();
        for (AdminRolePermission row : rows) {
            permissions.add(row.getPermissionCode());
        }
        return permissions;
    }

    public boolean hasPermission(User user, String permission) {
        if (user == null || permission == null || permission.trim().isEmpty()) {
            return false;
        }
        if ("SUPER".equalsIgnoreCase(user.getAdminRole())) {
            return true;
        }
        Set<String> permissions = getPermissions(user.getAdminRole());
        if (permissions.contains("*") || permissions.contains(permission)) {
            return true;
        }
        int split = permission.indexOf(':');
        return split > 0 && permissions.contains(permission.substring(0, split) + ":*");
    }

    public List<AdminPermission> listPermissions() {
        QueryWrapper<AdminPermission> wrapper = new QueryWrapper<>();
        wrapper.orderByAsc("module", "action");
        return permissionMapper.selectList(wrapper);
    }

    public List<String> listRoles() {
        Set<String> roles = new LinkedHashSet<>(BUILT_IN_ROLES);
        QueryWrapper<AdminRolePermission> wrapper = new QueryWrapper<>();
        wrapper.select("distinct role_code");
        for (AdminRolePermission row : rolePermissionMapper.selectList(wrapper)) {
            if (row.getRoleCode() != null) {
                roles.add(row.getRoleCode());
            }
        }
        return new ArrayList<>(roles);
    }

    public Set<String> listRolePermissions(String roleCode) {
        return getPermissions(roleCode);
    }

    @Transactional(rollbackFor = Exception.class)
    public void updateRolePermissions(String roleCode, List<String> permissionCodes) {
        String normalizedRole = roleCode == null ? "" : roleCode.trim().toUpperCase();
        if (normalizedRole.isEmpty() || "SUPER".equals(normalizedRole)) {
            throw new IllegalArgumentException("SUPER 角色权限不可修改");
        }
        QueryWrapper<AdminRolePermission> deleteWrapper = new QueryWrapper<>();
        deleteWrapper.eq("role_code", normalizedRole);
        rolePermissionMapper.delete(deleteWrapper);
        if (permissionCodes == null) {
            return;
        }
        for (String code : permissionCodes) {
            if (code == null || code.trim().isEmpty()) {
                continue;
            }
            AdminRolePermission relation = new AdminRolePermission();
            relation.setRoleCode(normalizedRole);
            relation.setPermissionCode(code.trim());
            rolePermissionMapper.insert(relation);
        }
    }
}
