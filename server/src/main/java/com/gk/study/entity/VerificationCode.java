package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_verification_code")
public class VerificationCode implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String scene;
    private String channel;
    private String target;
    private String codeHash;
    private String expireTime;
    private Integer used;
    private Integer attemptCount;
    private String requestIp;
    private String createTime;
}
