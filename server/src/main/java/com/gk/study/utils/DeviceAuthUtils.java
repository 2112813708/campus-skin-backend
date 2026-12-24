package com.gk.study.utils;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

public final class DeviceAuthUtils {

    private DeviceAuthUtils() {
    }

    public static String sign(String secret, String... parts) {
        StringBuilder source = new StringBuilder();
        for (String part : parts) {
            source.append(part == null ? "" : part);
        }
        return hmacSha256(secret, source.toString());
    }

    public static boolean verify(String secret, String signature, String... parts) {
        String expected = sign(secret, parts);
        return constantTimeEquals(expected, signature);
    }

    public static boolean timestampValid(Long timestamp, long maxSkewMillis) {
        if (timestamp == null) {
            return false;
        }
        return Math.abs(System.currentTimeMillis() - timestamp) <= maxSkewMillis;
    }

    private static String hmacSha256(String secret, String content) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(
                    (secret == null ? "" : secret).getBytes(StandardCharsets.UTF_8),
                    "HmacSHA256"));
            byte[] bytes = mac.doFinal(content.getBytes(StandardCharsets.UTF_8));
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) {
                result.append(String.format("%02x", value & 0xFF));
            }
            return result.toString();
        } catch (Exception e) {
            throw new IllegalStateException("设备签名失败", e);
        }
    }

    private static boolean constantTimeEquals(String left, String right) {
        if (left == null || right == null || left.length() != right.length()) {
            return false;
        }
        int diff = 0;
        for (int i = 0; i < left.length(); i++) {
            diff |= left.charAt(i) ^ right.charAt(i);
        }
        return diff == 0;
    }
}
