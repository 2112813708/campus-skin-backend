package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_thing_sku")
public class ThingSku implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long thingId;
    @TableField
    public String specName;
    @TableField
    public String specValue;
    @TableField
    public String price;
    @TableField
    public Integer stock;
    @TableField
    public String image;
    @TableField
    public Integer status;
    @TableField
    public String createTime;
    @TableField
    public String updateTime;
}
