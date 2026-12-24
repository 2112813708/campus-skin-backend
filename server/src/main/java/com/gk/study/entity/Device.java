package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_device")
public class Device implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public String deviceId;
    @TableField
    public String deviceName;
    @TableField
    public String location;
    @TableField
    public String deviceSecret;
    @TableField
    public String firmwareVersion;
    @TableField
    public String status;
    @TableField
    public String lastSeenTime;
    @TableField
    public String capabilities;
    @TableField
    public String createTime;
    @TableField
    public String updateTime;
}
