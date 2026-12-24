package com.gk.study.payment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.gk.study.entity.Order;
import com.gk.study.entity.PaymentRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

@Component
public class WechatPaymentProvider implements PaymentProvider {

    private static final String HOST = "https://api.mch.weixin.qq.com";
    private static final String CREATE_PATH = "/v3/pay/transactions/native";

    @Value("${payment.wechat.enabled:false}")
    private boolean enabled;
    @Value("${payment.wechat.app-id:}")
    private String appId;
    @Value("${payment.wechat.mch-id:}")
    private String mchId;
    @Value("${payment.wechat.serial-no:}")
    private String serialNo;
    @Value("${payment.wechat.private-key-path:}")
    private String privateKeyPath;
    @Value("${payment.wechat.api-v3-key:}")
    private String apiV3Key;
    @Value("${payment.wechat.platform-cert-path:}")
    private String platformCertPath;
    @Value("${payment.wechat.notify-url:}")
    private String notifyUrl;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public String code() {
        return "WECHAT";
    }

    @Override
    public boolean enabled() {
        return enabled && StringUtils.hasText(appId) && StringUtils.hasText(mchId)
                && StringUtils.hasText(serialNo) && StringUtils.hasText(privateKeyPath)
                && StringUtils.hasText(apiV3Key) && StringUtils.hasText(notifyUrl);
    }

    @Override
    public PaymentCreateResult create(PaymentRecord record, Order order) {
        assertConfigured();
        try {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("appid", appId);
            body.put("mchid", mchId);
            body.put("description", "校园美妆订单 " + order.getOrderNumber());
            body.put("out_trade_no", record.getPaymentNo());
            body.put("notify_url", notifyUrl);
            Map<String, Object> amount = new LinkedHashMap<>();
            amount.put("total", new BigDecimal(record.getAmount())
                    .multiply(new BigDecimal("100")).intValueExact());
            amount.put("currency", "CNY");
            body.put("amount", amount);

            String requestBody = objectMapper.writeValueAsString(body);
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("Accept", "application/json");
            headers.set("Authorization", buildAuthorization("POST", CREATE_PATH, requestBody));
            HttpEntity<String> request = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = new RestTemplate().postForEntity(
                    HOST + CREATE_PATH, request, String.class);
            JsonNode responseJson = objectMapper.readTree(response.getBody());
            String codeUrl = responseJson.path("code_url").asText();
            if (!StringUtils.hasText(codeUrl)) {
                throw new IllegalStateException("微信支付未返回二维码");
            }
            PaymentCreateResult result = new PaymentCreateResult();
            result.setStatus("CREATED");
            result.setCodeUrl(codeUrl);
            result.setRawPayload(response.getBody());
            return result;
        } catch (IllegalStateException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalStateException("微信支付下单失败", e);
        }
    }

    @Override
    public PaymentNotification parseCallback(Map<String, String> params,
                                             HttpHeaders headers,
                                             String body) {
        assertConfigured();
        String timestamp = headers.getFirst("Wechatpay-Timestamp");
        String nonce = headers.getFirst("Wechatpay-Nonce");
        String signature = headers.getFirst("Wechatpay-Signature");
        String certificateSerial = headers.getFirst("Wechatpay-Serial");
        if (!StringUtils.hasText(timestamp) || !StringUtils.hasText(nonce)
                || !StringUtils.hasText(signature) || !StringUtils.hasText(certificateSerial)) {
            throw new IllegalArgumentException("微信支付回调签名头不完整");
        }
        if (!StringUtils.hasText(platformCertPath)) {
            throw new IllegalStateException("未配置微信支付平台证书，拒绝处理回调");
        }
        PublicKey platformPublicKey = PaymentCryptoUtils.loadPublicKey(platformCertPath);
        String message = timestamp + "\n" + nonce + "\n" + body + "\n";
        if (!PaymentCryptoUtils.verifySha256Rsa(message, signature, platformPublicKey)) {
            throw new IllegalArgumentException("微信支付回调验签失败");
        }

        try {
            JsonNode root = objectMapper.readTree(body);
            JsonNode resource = root.path("resource");
            String plainText = decryptResource(
                    resource.path("ciphertext").asText(),
                    resource.path("nonce").asText(),
                    resource.path("associated_data").asText());
            JsonNode transaction = objectMapper.readTree(plainText);
            PaymentNotification notification = new PaymentNotification();
            notification.setSuccess("SUCCESS".equals(transaction.path("trade_state").asText()));
            notification.setOrderNumber(transaction.path("out_trade_no").asText());
            notification.setTransactionId(transaction.path("transaction_id").asText());
            JsonNode total = transaction.path("amount").path("total");
            if (!total.isMissingNode()) {
                notification.setAmount(new BigDecimal(total.asInt()).movePointLeft(2));
            }
            notification.setRawPayload(plainText);
            return notification;
        } catch (IllegalArgumentException e) {
            throw e;
        } catch (Exception e) {
            throw new IllegalArgumentException("微信支付回调解密失败", e);
        }
    }

    private String buildAuthorization(String method, String path, String body) {
        String timestamp = String.valueOf(Instant.now().getEpochSecond());
        String nonce = randomNonce();
        String message = method + "\n" + path + "\n" + timestamp + "\n" + nonce + "\n" + body + "\n";
        PrivateKey privateKey = PaymentCryptoUtils.loadPrivateKey(privateKeyPath);
        String signature = PaymentCryptoUtils.signSha256Rsa(message, privateKey);
        return "WECHATPAY2-SHA256-RSA2048 "
                + "mchid=\"" + mchId + "\","
                + "nonce_str=\"" + nonce + "\","
                + "signature=\"" + signature + "\","
                + "timestamp=\"" + timestamp + "\","
                + "serial_no=\"" + serialNo + "\"";
    }

    private String decryptResource(String ciphertext, String nonce, String associatedData) {
        try {
            byte[] key = apiV3Key.getBytes(StandardCharsets.UTF_8);
            if (key.length != 16 && key.length != 24 && key.length != 32) {
                throw new IllegalArgumentException("微信支付 API v3 密钥长度必须为 16/24/32 字节");
            }
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, nonce.getBytes(StandardCharsets.UTF_8)));
            if (StringUtils.hasText(associatedData)) {
                cipher.updateAAD(associatedData.getBytes(StandardCharsets.UTF_8));
            }
            return new String(cipher.doFinal(Base64.getDecoder().decode(ciphertext)),
                    StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw new IllegalArgumentException("微信支付回调数据解密失败", e);
        }
    }

    private String randomNonce() {
        byte[] bytes = new byte[16];
        new SecureRandom().nextBytes(bytes);
        StringBuilder builder = new StringBuilder();
        for (byte b : bytes) {
            builder.append(String.format("%02x", b));
        }
        return builder.toString();
    }

    private void assertConfigured() {
        if (!enabled()) {
            throw new IllegalStateException("微信支付未配置");
        }
    }
}
