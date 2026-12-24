package com.gk.study.payment;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

final class PaymentCryptoUtils {

    private PaymentCryptoUtils() {
    }

    static PrivateKey loadPrivateKey(String path) {
        try {
            String pem = new String(Files.readAllBytes(Paths.get(path)), StandardCharsets.UTF_8);
            String content = pem
                    .replace("-----BEGIN PRIVATE KEY-----", "")
                    .replace("-----END PRIVATE KEY-----", "")
                    .replace("-----BEGIN RSA PRIVATE KEY-----", "")
                    .replace("-----END RSA PRIVATE KEY-----", "")
                    .replaceAll("\\s", "");
            byte[] keyBytes = Base64.getDecoder().decode(content);
            if (pem.contains("BEGIN RSA PRIVATE KEY")) {
                keyBytes = wrapPkcs1PrivateKey(keyBytes);
            }
            return KeyFactory.getInstance("RSA").generatePrivate(new PKCS8EncodedKeySpec(keyBytes));
        } catch (Exception e) {
            throw new IllegalStateException("支付私钥读取失败: " + path, e);
        }
    }

    static PublicKey loadPublicKey(String path) {
        try {
            byte[] fileBytes = Files.readAllBytes(Paths.get(path));
            String pem = new String(fileBytes, StandardCharsets.UTF_8);
            if (pem.contains("BEGIN CERTIFICATE")) {
                try (java.io.ByteArrayInputStream input = new java.io.ByteArrayInputStream(fileBytes)) {
                    X509Certificate certificate = (X509Certificate) CertificateFactory
                            .getInstance("X.509").generateCertificate(input);
                    return certificate.getPublicKey();
                }
            }
            String content = pem
                    .replace("-----BEGIN PUBLIC KEY-----", "")
                    .replace("-----END PUBLIC KEY-----", "")
                    .replaceAll("\\s", "");
            return KeyFactory.getInstance("RSA").generatePublic(
                    new X509EncodedKeySpec(Base64.getDecoder().decode(content)));
        } catch (Exception e) {
            throw new IllegalStateException("支付公钥读取失败: " + path, e);
        }
    }

    static String signSha256Rsa(String content, PrivateKey privateKey) {
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initSign(privateKey);
            signature.update(content.getBytes(StandardCharsets.UTF_8));
            return Base64.getEncoder().encodeToString(signature.sign());
        } catch (Exception e) {
            throw new IllegalStateException("支付请求签名失败", e);
        }
    }

    static boolean verifySha256Rsa(String content, String signatureValue, PublicKey publicKey) {
        try {
            Signature signature = Signature.getInstance("SHA256withRSA");
            signature.initVerify(publicKey);
            signature.update(content.getBytes(StandardCharsets.UTF_8));
            return signature.verify(Base64.getDecoder().decode(signatureValue));
        } catch (Exception e) {
            return false;
        }
    }

    static String urlEncode(String value) {
        try {
            return java.net.URLEncoder.encode(value, "UTF-8");
        } catch (Exception e) {
            throw new IllegalStateException("URL 编码失败", e);
        }
    }

    private static byte[] wrapPkcs1PrivateKey(byte[] pkcs1) throws Exception {
        byte[] algorithmId = new byte[]{
                0x30, 0x0d, 0x06, 0x09, 0x2a, (byte) 0x86, 0x48,
                (byte) 0x86, (byte) 0xf7, 0x0d, 0x01, 0x01, 0x01, 0x05, 0x00
        };
        byte[] version = new byte[]{0x02, 0x01, 0x00};
        byte[] octetString = derEncode((byte) 0x04, pkcs1);
        ByteArrayOutputStream content = new ByteArrayOutputStream();
        content.write(version);
        content.write(algorithmId);
        content.write(octetString);
        return derEncode((byte) 0x30, content.toByteArray());
    }

    private static byte[] derEncode(byte tag, byte[] content) throws Exception {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        output.write(tag);
        if (content.length < 128) {
            output.write(content.length);
        } else {
            byte[] lengthBytes = toUnsignedBytes(content.length);
            output.write(0x80 | lengthBytes.length);
            output.write(lengthBytes);
        }
        output.write(content);
        return output.toByteArray();
    }

    private static byte[] toUnsignedBytes(int value) {
        int length = 1;
        while ((value >>> (length * 8)) != 0) {
            length++;
        }
        byte[] result = new byte[length];
        for (int i = length - 1; i >= 0; i--) {
            result[i] = (byte) (value & 0xff);
            value >>>= 8;
        }
        return result;
    }
}
