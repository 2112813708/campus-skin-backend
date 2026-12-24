package com.gk.study.utils;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * Refresh Token Cookie 读写工具。
 */
public final class AuthCookieUtils {

    public static final String USER_REFRESH_COOKIE = "REFRESH_TOKEN";
    public static final String ADMIN_REFRESH_COOKIE = "ADMIN_REFRESH_TOKEN";

    private AuthCookieUtils() {
    }

    public static String cookieName(String type) {
        return "admin".equalsIgnoreCase(type) ? ADMIN_REFRESH_COOKIE : USER_REFRESH_COOKIE;
    }

    public static void addRefreshCookie(HttpServletResponse response, String type, String token,
                                        boolean secure, int days) {
        ResponseCookie cookie = ResponseCookie.from(cookieName(type), token)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/api")
                .maxAge(days * 24L * 60L * 60L)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public static void clearRefreshCookie(HttpServletResponse response, String type, boolean secure) {
        ResponseCookie cookie = ResponseCookie.from(cookieName(type), "")
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path("/api")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public static String readRefreshToken(HttpServletRequest request, String type) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        String name = cookieName(type);
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
