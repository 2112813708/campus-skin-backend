package com.gk.study.payment;

import lombok.Data;

@Data
public class PaymentCreateResult {
    private String status;
    private String transactionId;
    private String payUrl;
    private String codeUrl;
    private String rawPayload;
}
