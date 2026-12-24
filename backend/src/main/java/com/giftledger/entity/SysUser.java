package com.giftledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 系统用户表
 */
@Data
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 登录账号 */
    private String username;

    /** BCrypt 加密后的密码，不向前端返回 */
    private String passwordHash;

    /** 真实姓名 */
    private String realName;

    /** 角色：admin 管理员 / normal 录入用户 / viewer 只读用户 */
    private String role;

    /** 状态：1 启用 / 0 停用。用户只停用不删除，停用后不能登录 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
