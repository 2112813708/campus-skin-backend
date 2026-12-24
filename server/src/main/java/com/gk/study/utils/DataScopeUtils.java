package com.gk.study.utils;

import com.gk.study.permission.DataScope;

import javax.servlet.http.HttpServletRequest;

public final class DataScopeUtils {

    private DataScopeUtils() {
    }

    public static DataScope getScope(HttpServletRequest request) {
        if (request == null) {
            return DataScope.SELF;
        }
        Object value = request.getAttribute("_adminDataScope");
        return DataScope.from(value == null ? null : String.valueOf(value));
    }

    public static String getOperatorId(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Object value = request.getAttribute("_adminUserId");
        return value == null ? null : String.valueOf(value);
    }

    public static String todayStartMillis() {
        java.time.LocalDate today = java.time.LocalDate.now();
        return String.valueOf(today.atStartOfDay(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli());
    }
}
