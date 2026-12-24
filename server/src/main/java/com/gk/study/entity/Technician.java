package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import org.springframework.web.multipart.MultipartFile;

import java.io.Serializable;

@Data
@TableName("b_technician")
public class Technician implements Serializable {

    @TableId(value = "id", type = IdType.AUTO)
    public String id;

    @TableField
    public String name;

    @TableField
    public String avatar;

    @TableField(exist = false)
    public MultipartFile avatarFile;

    @TableField
    public String specialty;

    @TableField
    public String intro;

    @TableField
    public String status;

    @TableField
    public String createTime;
}