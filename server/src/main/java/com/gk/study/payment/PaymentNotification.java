package com.gk.study.payment;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class PaymentNotification {
    private boolean success;
    private String orderNumber;
    private String transactionId;
    private BigDecimal amount;
    private String rawPayload;
}
