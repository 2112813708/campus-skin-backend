package com.gk.study.permission;

public enum DataScope {
    ALL,
    TODAY,
    SELF;

    public static DataScope from(String value) {
        if (value == null) {
            return ALL;
        }
        try {
            return valueOf(value.trim().toUpperCase());
        } catch (Exception ignored) {
            return ALL;
        }
    }
}
