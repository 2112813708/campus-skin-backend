package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;
import java.time.LocalDateTime;

@Data
@TableName("b_refresh_token")
public class RefreshToken implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    @TableField("user_id")
    private Long userId;
    @TableField("token_hash")
    private String tokenHash;
    @TableField("expire_time")
    private LocalDateTime expireTime;
    @TableField("revoked")
    private Integer revoked;
    @TableField("device_info")
    private String deviceInfo;
    @TableField("create_time")
    private LocalDateTime createTime;
    @TableField("last_used_time")
    private LocalDateTime lastUsedTime;
}
