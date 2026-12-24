package com.gk.study.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.io.Serializable;

@Data
@TableName("b_admin_role_permission")
public class AdminRolePermission implements Serializable {
    @TableId(value = "id", type = IdType.AUTO)
    private Long id;
    private String roleCode;
    private String permissionCode;
    private String createTime;
}
