package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_promotion")
public class Promotion implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public String name;
    @TableField
    public String type;
    @TableField
    public String thresholdAmount;
    @TableField
    public String discountAmount;
    @TableField
    public String discountRate;
    @TableField
    public String scopeType;
    @TableField
    public Long scopeId;
    @TableField
    public Integer stackable;
    @TableField
    public String startTime;
    @TableField
    public String endTime;
    @TableField
    public Integer status;
    @TableField
    public java.math.BigDecimal spendBudget;
    @TableField
    public java.math.BigDecimal actualSpend;
    @TableField
    public String createTime;
    @TableField
    public String updateTime;
}
