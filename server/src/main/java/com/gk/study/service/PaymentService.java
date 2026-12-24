package com.gk.study.service;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.gk.study.entity.Order;
import com.gk.study.entity.PaymentRecord;
import com.gk.study.mapper.PaymentRecordMapper;
import com.gk.study.payment.PaymentCreateResult;
import com.gk.study.payment.PaymentNotification;
import com.gk.study.payment.PaymentProvider;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class PaymentService {

    private static final Logger logger = LoggerFactory.getLogger(PaymentService.class);
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    @Autowired
    private List<PaymentProvider> providers;

    @Autowired
    private PaymentRecordMapper paymentRecordMapper;

    @Autowired
    private OrderService orderService;

    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> createPayment(String userId, String orderNumber, String providerCode) {
        PaymentProvider provider = getProvider(providerCode);
        Order order = orderService.getOrderByOrderNumber(orderNumber);
        if (order == null || !String.valueOf(userId).equals(order.getUserId())) {
            throw new IllegalArgumentException("订单不存在或不属于当前用户");
        }
        if (!"1".equals(order.getStatus())) {
            throw new IllegalArgumentException("该订单当前不可支付");
        }
        BigDecimal amount;
        try {
            amount = new BigDecimal(order.getPrice()).setScale(2);
        } catch (Exception e) {
            throw new IllegalArgumentException("订单金额异常");
        }
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("订单金额必须大于 0");
        }

        PaymentRecord record = new PaymentRecord();
        record.setPaymentNo("PAY" + System.currentTimeMillis()
                + UUID.randomUUID().toString().replace("-", "").substring(0, 8).toUpperCase());
        record.setOrderId(order.getId());
        record.setOrderNumber(order.getOrderNumber());
        record.setUserId(Long.parseLong(userId));
        record.setProvider(provider.code());
        record.setAmount(amount.toPlainString());
        record.setStatus("CREATED");
        record.setCreateTime(LocalDateTime.now().format(DATE_TIME));
        record.setUpdateTime(record.getCreateTime());
        paymentRecordMapper.insert(record);

        PaymentCreateResult createResult;
        try {
            createResult = provider.create(record, order);
            record.setRequestPayload(createResult.getRawPayload());
            record.setTransactionId(createResult.getTransactionId());
            record.setStatus(createResult.getStatus());
            record.setUpdateTime(LocalDateTime.now().format(DATE_TIME));
            if ("PAID".equals(createResult.getStatus())) {
                record.setPayTime(record.getUpdateTime());
            }
            paymentRecordMapper.updateById(record);
            if ("PAID".equals(createResult.getStatus())) {
                orderService.markOrderPaid(order.getId());
            }
        } catch (RuntimeException e) {
            record.setStatus("FAILED");
            record.setFailReason(limit(e.getMessage(), 500));
            record.setUpdateTime(LocalDateTime.now().format(DATE_TIME));
            paymentRecordMapper.updateById(record);
            throw e;
        }

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("paymentNo", record.getPaymentNo());
        result.put("provider", record.getProvider());
        result.put("status", record.getStatus());
        result.put("amount", record.getAmount());
        result.put("payUrl", createResult.getPayUrl());
        result.put("codeUrl", createResult.getCodeUrl());
        return result;
    }

    public Map<String, Object> getPayment(String userId, String paymentNo) {
        PaymentRecord record = findByPaymentNo(paymentNo);
        if (record == null || !String.valueOf(record.getUserId()).equals(userId)) {
            throw new IllegalArgumentException("支付记录不存在");
        }
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("paymentNo", record.getPaymentNo());
        result.put("provider", record.getProvider());
        result.put("status", record.getStatus());
        result.put("amount", record.getAmount());
        result.put("transactionId", record.getTransactionId());
        result.put("payTime", record.getPayTime());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public PaymentNotification handleCallback(String providerCode,
                                              Map<String, String> params,
                                              HttpHeaders headers,
                                              String body) {
        PaymentProvider provider = getProvider(providerCode);
        PaymentNotification notification = provider.parseCallback(params, headers, body);
        if (!StringUtils.hasText(notification.getOrderNumber())) {
            throw new IllegalArgumentException("支付回调缺少商户订单号");
        }
        PaymentRecord record = findByPaymentNo(notification.getOrderNumber());
        if (record == null) {
            throw new IllegalArgumentException("支付流水不存在");
        }
        if (!record.getProvider().equalsIgnoreCase(provider.code())) {
            throw new IllegalArgumentException("支付渠道不匹配");
        }
        if (notification.getAmount() != null
                && new BigDecimal(record.getAmount()).compareTo(notification.getAmount()) != 0) {
            throw new IllegalArgumentException("支付回调金额不匹配");
        }
        record.setCallbackPayload(limit(notification.getRawPayload(), 60000));
        record.setUpdateTime(LocalDateTime.now().format(DATE_TIME));
        if (!notification.isSuccess()) {
            record.setStatus("FAILED");
            record.setFailReason("支付机构返回非成功状态");
            paymentRecordMapper.updateById(record);
            return notification;
        }
        if ("PAID".equals(record.getStatus())) {
            return notification;
        }
        if (!"CREATED".equals(record.getStatus())) {
            throw new IllegalArgumentException("支付流水状态不可确认");
        }
        record.setStatus("PAID");
        record.setTransactionId(limit(notification.getTransactionId(), 128));
        record.setPayTime(record.getUpdateTime());
        paymentRecordMapper.updateById(record);
        orderService.markOrderPaid(record.getOrderId());
        logger.info("支付回调确认成功 paymentNo={}, provider={}, orderNumber={}",
                record.getPaymentNo(), record.getProvider(), record.getOrderNumber());
        return notification;
    }

    private PaymentProvider getProvider(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase();
        for (PaymentProvider provider : providers) {
            if (provider.code().equals(normalized)) {
                if (!provider.enabled()) {
                    throw new IllegalArgumentException(provider.code() + " 支付渠道未启用或配置不完整");
                }
                return provider;
            }
        }
        throw new IllegalArgumentException("不支持的支付渠道");
    }

    private PaymentRecord findByPaymentNo(String paymentNo) {
        if (!StringUtils.hasText(paymentNo)) {
            return null;
        }
        QueryWrapper<PaymentRecord> wrapper = new QueryWrapper<>();
        wrapper.eq("payment_no", paymentNo).last("limit 1");
        return paymentRecordMapper.selectOne(wrapper);
    }

    private String limit(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
