package com.gk.study.payment;

import com.gk.study.entity.Order;
import com.gk.study.entity.PaymentRecord;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.Map;

@Component
public class SandboxPaymentProvider implements PaymentProvider {

    @Value("${payment.sandbox.enabled:false}")
    private boolean enabled;

    @Override
    public String code() {
        return "SANDBOX";
    }

    @Override
    public boolean enabled() {
        return enabled;
    }

    @Override
    public PaymentCreateResult create(PaymentRecord record, Order order) {
        PaymentCreateResult result = new PaymentCreateResult();
        result.setStatus("PAID");
        result.setTransactionId("SANDBOX-" + record.getPaymentNo());
        result.setRawPayload("sandbox payment completed locally");
        return result;
    }

    @Override
    public PaymentNotification parseCallback(Map<String, String> params,
                                             HttpHeaders headers,
                                             String body) {
        PaymentNotification notification = new PaymentNotification();
        notification.setSuccess(true);
        notification.setOrderNumber(params.get("orderNumber"));
        notification.setTransactionId(params.get("transactionId"));
        if (params.get("amount") != null) {
            notification.setAmount(new BigDecimal(params.get("amount")));
        }
        notification.setRawPayload(body);
        return notification;
    }
}
