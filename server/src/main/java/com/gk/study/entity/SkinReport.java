package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_skin_report")
public class SkinReport implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    public Long id;
    @TableField
    public Long userId;
    @TableField
    public String image;
    @TableField
    public String skinType;
    @TableField
    public Integer skinScore;
    @TableField
    public Integer oilScore;
    @TableField
    public Integer moistureScore;
    @TableField
    public Integer sensitivityScore;
    @TableField
    public Integer acneScore;
    @TableField
    public Integer rednessScore;
    @TableField
    public Integer poresScore;
    @TableField
    public Integer darkCircleScore;
    @TableField
    public String advice;
    @TableField
    public String detector;
    @TableField
    public Integer qualityScore;
    @TableField
    public String qualityJson;
    @TableField
    public String scoreVersion;

    @TableField(exist = false)
    public java.util.List<String> routine;
    @TableField(exist = false)
    public java.util.List<String> qualityWarnings;
    @TableField
    public String createTime;
}
