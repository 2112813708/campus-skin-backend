package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_payment_record")
public class PaymentRecord implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String paymentNo;
    private Long orderId;
    private String orderNumber;
    private Long userId;
    private String provider;
    private String amount;
    private String status;
    private String transactionId;
    private String requestPayload;
    private String callbackPayload;
    private String failReason;
    private String createTime;
    private String payTime;
    private String updateTime;
}
