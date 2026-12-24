package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_appointment")
public class Appointment implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    public String id;

    @TableField
    public String userId;

    @TableField
    public String technicianId;

    @TableField
    public String studioId;

    @TableField
    public String appointmentDate;

    @TableField
    public String appointmentTime;

    @TableField
    public String status;

    @TableField
    public String remark;

    @TableField
    public String createTime;

    @TableField(exist = false)
    public String technicianName;

    @TableField(exist = false)
    public String studioName;

    @TableField(exist = false)
    public String userName;
}