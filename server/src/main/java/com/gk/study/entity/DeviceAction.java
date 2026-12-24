package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_device_action")
public class DeviceAction implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long decisionId;
    @TableField
    public String deviceId;
    @TableField
    public String commandType;
    @TableField
    public String commandPayload;
    @TableField
    public String status;
    @TableField
    public String reason;
    @TableField
    public String resultPayload;
    @TableField
    public Long requestedBy;
    @TableField
    public String expiresAt;
    @TableField
    public String sentTime;
    @TableField
    public String ackTime;
    @TableField
    public String createTime;
    @TableField
    public String updateTime;
}
