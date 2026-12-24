package com.gk.study.payment;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.gk.study.entity.Order;
import com.gk.study.entity.PaymentRecord;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Component
public class AlipayPaymentProvider implements PaymentProvider {

    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Value("${payment.alipay.enabled:false}")
    private boolean enabled;
    @Value("${payment.alipay.app-id:}")
    private String appId;
    @Value("${payment.alipay.private-key-path:}")
    private String privateKeyPath;
    @Value("${payment.alipay.public-key-path:}")
    private String publicKeyPath;
    @Value("${payment.alipay.gateway:https://openapi.alipay.com/gateway.do}")
    private String gateway;
    @Value("${payment.alipay.notify-url:}")
    private String notifyUrl;
    @Value("${payment.alipay.return-url:}")
    private String returnUrl;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public String code() {
        return "ALIPAY";
    }

    @Override
    public boolean enabled() {
        return enabled && StringUtils.hasText(appId)
                && StringUtils.hasText(privateKeyPath)
                && StringUtils.hasText(publicKeyPath);
    }

    @Override
    public PaymentCreateResult create(PaymentRecord record, Order order) {
        assertConfigured();
        try {
            Map<String, String> params = new LinkedHashMap<>();
            params.put("app_id", appId);
            params.put("method", "alipay.trade.page.pay");
            params.put("format", "JSON");
            params.put("charset", "utf-8");
            params.put("sign_type", "RSA2");
            params.put("timestamp", LocalDateTime.now().format(TIMESTAMP));
            params.put("version", "1.0");
            params.put("notify_url", notifyUrl);
            params.put("return_url", returnUrl);

            Map<String, Object> bizContent = new LinkedHashMap<>();
            bizContent.put("out_trade_no", record.getPaymentNo());
            bizContent.put("product_code", "FAST_INSTANT_TRADE_PAY");
            bizContent.put("subject", "校园美妆订单 " + order.getOrderNumber());
            bizContent.put("total_amount", new BigDecimal(record.getAmount()).setScale(2).toPlainString());
            params.put("biz_content", objectMapper.writeValueAsString(bizContent));

            String signContent = canonical(params);
            params.put("sign", PaymentCryptoUtils.signSha256Rsa(
                    signContent, PaymentCryptoUtils.loadPrivateKey(privateKeyPath)));

            List<String> query = new ArrayList<>();
            for (Map.Entry<String, String> entry : params.entrySet()) {
                query.add(PaymentCryptoUtils.urlEncode(entry.getKey())
                        + "=" + PaymentCryptoUtils.urlEncode(entry.getValue()));
            }

            PaymentCreateResult result = new PaymentCreateResult();
            result.setStatus("CREATED");
            result.setPayUrl(gateway + "?" + String.join("&", query));
            result.setRawPayload(signContent);
            return result;
        } catch (Exception e) {
            throw new IllegalStateException("支付宝下单失败", e);
        }
    }

    @Override
    public PaymentNotification parseCallback(Map<String, String> params,
                                             HttpHeaders headers,
                                             String body) {
        assertConfigured();
        String receivedSign = params.get("sign");
        if (!StringUtils.hasText(receivedSign)) {
            throw new IllegalArgumentException("支付宝回调缺少签名");
        }
        Map<String, String> verifyParams = new LinkedHashMap<>(params);
        verifyParams.remove("sign");
        verifyParams.remove("sign_type");
        PublicKey publicKey = PaymentCryptoUtils.loadPublicKey(publicKeyPath);
        if (!PaymentCryptoUtils.verifySha256Rsa(canonical(verifyParams), receivedSign, publicKey)) {
            throw new IllegalArgumentException("支付宝回调验签失败");
        }
        if (!appId.equals(params.get("app_id"))) {
            throw new IllegalArgumentException("支付宝回调应用不匹配");
        }

        PaymentNotification notification = new PaymentNotification();
        notification.setSuccess("TRADE_SUCCESS".equals(params.get("trade_status"))
                || "TRADE_FINISHED".equals(params.get("trade_status")));
        notification.setOrderNumber(params.get("out_trade_no"));
        notification.setTransactionId(params.get("trade_no"));
        if (StringUtils.hasText(params.get("total_amount"))) {
            notification.setAmount(new BigDecimal(params.get("total_amount")));
        }
        notification.setRawPayload(body);
        return notification;
    }

    private void assertConfigured() {
        if (!enabled()) {
            throw new IllegalStateException("支付宝支付未配置");
        }
    }

    private String canonical(Map<String, String> params) {
        List<String> keys = new ArrayList<>(params.keySet());
        Collections.sort(keys);
        List<String> pairs = new ArrayList<>();
        for (String key : keys) {
            String value = params.get(key);
            if (value != null && !value.isEmpty()) {
                pairs.add(key + "=" + value);
            }
        }
        return String.join("&", pairs);
    }
}
