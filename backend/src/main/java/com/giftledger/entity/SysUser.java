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

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
