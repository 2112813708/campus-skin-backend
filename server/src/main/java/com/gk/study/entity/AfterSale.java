package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_after_sale")
public class AfterSale implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long orderId;
    @TableField
    public Long userId;
    @TableField
    public String type;
    @TableField
    public String reason;
    @TableField
    public String description;
    @TableField
    public String status;
    @TableField
    public String reviewRemark;
    @TableField
    public String dueTime;
    @TableField
    public Integer escalationLevel;
    @TableField
    public String reminderTime;
    @TableField
    public String closedTime;
    @TableField
    public String createTime;
    @TableField
    public String updateTime;
}
