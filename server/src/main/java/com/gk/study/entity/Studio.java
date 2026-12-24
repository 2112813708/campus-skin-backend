package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_studio")
public class Studio implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    public String id;

    @TableField
    public String name;

    @TableField
    public String location;

    @TableField
    public String description;

    @TableField
    public String status;

    @TableField
    public String currentAppointmentId;

    @TableField
    public String createTime;
}