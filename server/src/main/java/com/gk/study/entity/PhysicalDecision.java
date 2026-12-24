package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_physical_decision")
public class PhysicalDecision implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public String decisionNo;
    @TableField
    public String deviceId;
    @TableField
    public String triggerType;
    @TableField
    public String triggerValue;
    @TableField
    public String contextJson;
    @TableField
    public String ruleCode;
    @TableField
    public String actionType;
    @TableField
    public String actionPayload;
    @TableField
    public String expectedEffect;
    @TableField
    public String actualEffect;
    @TableField
    public String status;
    @TableField
    public java.math.BigDecimal confidence;
    @TableField
    public java.math.BigDecimal baselineTemperature;
    @TableField
    public java.math.BigDecimal baselineHumidity;
    @TableField
    public java.math.BigDecimal baselineLight;
    @TableField
    public String effectStartTime;
    @TableField
    public String completedTime;
    @TableField
    public String createTime;
    @TableField
    public String updateTime;

    @TableField(exist = false)
    public DeviceAction latestAction;
}
