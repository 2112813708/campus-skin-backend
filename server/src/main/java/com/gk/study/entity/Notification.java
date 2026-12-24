package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_notification")
public class Notification implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long userId;
    @TableField
    public String title;
    @TableField
    public String content;
    @TableField
    public String type;
    @TableField
    public Integer isRead;
    @TableField
    public String createTime;
}
