package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.util.List;

@Data
@TableName("b_order")
public class Order implements Serializable {
    @TableId(value = "id",type = IdType.AUTO)
    public Long id;
    @TableField
    public String status;
    @TableField
    public String orderTime;
    @TableField
    public String payTime;
    @TableField
    public String thingId;
    @TableField
    public String userId;
    @TableField
    public String count;
    @TableField
    public String orderNumber; // 订单编号
    @TableField
    public String receiverAddress;
    @TableField
    public String receiverName;
    @TableField
    public String receiverPhone;
    @TableField
    public String remark;

    @TableField(exist = false)
    public String username; // 用户名
    @TableField(exist = false)
    public String title; // 商品名称
    @TableField(exist = false)
    public String cover; // 商品封面
    @TableField
    public String price; // 商品价格

    @TableField(exist = false)
    public String thingPrice; // 商品原单价，仅用于展示

    @TableField
    public String couponDiscount;//优惠价格

    @TableField
    public String promotionDiscount;

    @TableField
    public String idempotencyKey;

    @TableField
    public Long skuId;

    @TableField
    public Long ownerAdminId;

    @TableField
    public String logisticsCompany;

    @TableField
    public String trackingNo;

    @TableField
    public String shippedTime;

    @TableField
    public String receivedTime;

    @TableField
    public String cancelReason;

    @TableField
    public java.math.BigDecimal costAmount;

    @TableField
    public java.math.BigDecimal grossProfit;

    @TableField
    public java.math.BigDecimal grossMargin;

    @TableField
    public String settlementStatus;

    @TableField
    public String settledTime;

    @TableField
    public String recommendRequestId;

    @TableField
    public String channelCode;

    @TableField
    public Long promotionId;

    @TableField(exist = false)
    public String skuName;

    @TableField(exist = false)
    public List<java.util.Map<String, Object>> logisticsEvents;
}
