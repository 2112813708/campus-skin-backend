package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_points_ledger")
public class PointsLedger implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long userId;
    @TableField
    public Integer amount;
    @TableField
    public String source;
    @TableField
    public String sourceId;
    @TableField
    public String remark;
    @TableField
    public String expireTime;
    @TableField
    public String createTime;
}
