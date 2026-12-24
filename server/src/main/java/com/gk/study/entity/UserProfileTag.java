package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_user_profile_tag")
public class UserProfileTag implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long userId;
    @TableField
    public String tagType;
    @TableField
    public String tagValue;
    @TableField
    public Integer score;
    @TableField
    public String source;
    @TableField
    public Integer version;
    @TableField
    public String expireTime;
    @TableField
    public String updateTime;
}
