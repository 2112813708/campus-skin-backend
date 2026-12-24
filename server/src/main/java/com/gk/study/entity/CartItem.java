package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_cart_item")
public class CartItem implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long userId;
    @TableField
    public Long thingId;
    @TableField
    public Long skuId;
    @TableField
    public Integer quantity;
    @TableField
    public Integer checked;
    @TableField
    public String createTime;
    @TableField
    public String updateTime;
}
