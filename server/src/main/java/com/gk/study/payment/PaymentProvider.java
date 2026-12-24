package com.gk.study.payment;

import com.gk.study.entity.Order;
import com.gk.study.entity.PaymentRecord;
import org.springframework.http.HttpHeaders;

import java.util.Map;

public interface PaymentProvider {
    String code();

    boolean enabled();

    PaymentCreateResult create(PaymentRecord record, Order order);

    PaymentNotification parseCallback(Map<String, String> params, HttpHeaders headers, String body);
}
