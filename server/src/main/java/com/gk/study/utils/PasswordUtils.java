package com.gk.study.utils;

import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.util.DigestUtils;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

/**
 * 密码与登录令牌工具类。
 * 新密码统一使用 BCrypt 加密；历史 MD5 密码继续兼容校验。
 */
public final class PasswordUtils {

    private static final String LEGACY_SALT = "abcd1234";
    private static final BCryptPasswordEncoder ENCODER = new BCryptPasswordEncoder();

    private PasswordUtils() {
    }

    public static String encode(String rawPassword) {
        return ENCODER.encode(rawPassword == null ? "" : rawPassword);
    }

    public static boolean matches(String rawPassword, String encoded) {
        if (rawPassword == null || encoded == null || encoded.isEmpty()) {
            return false;
        }
        if (encoded.startsWith("$2a$") || encoded.startsWith("$2b$") || encoded.startsWith("$2y$")) {
            return ENCODER.matches(rawPassword, encoded);
        }
        String legacy = DigestUtils.md5DigestAsHex((rawPassword + LEGACY_SALT).getBytes(StandardCharsets.UTF_8));
        return legacy.equalsIgnoreCase(encoded);
    }

    public static String generateToken() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
