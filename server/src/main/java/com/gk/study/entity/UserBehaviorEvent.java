package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_user_behavior_event")
public class UserBehaviorEvent implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long userId;
    @TableField
    public String anonymousId;
    @TableField
    public String eventType;
    @TableField
    public Long thingId;
    @TableField
    public String scene;
    @TableField
    public String source;
    @TableField
    public String requestId;
    @TableField
    public String metadata;
    @TableField
    public String eventTime;
}
