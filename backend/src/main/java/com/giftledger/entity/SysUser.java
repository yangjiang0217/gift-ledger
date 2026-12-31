package com.giftledger.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 系统用户表
 *
 * 头像标了 updateStrategy = ALWAYS：默认策略下置空不写库，用户选过头像就再也换不回姓名首字。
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

    /** 头像：预置头像标识（如 g1）或自定义图片的 dataURL，空表示用姓名首字 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String avatar;

    /** 密码版本号：改密码或被管理员重置时 +1，旧 token 里的版本号一对不上就失效 */
    private Integer pwdVersion;

    /**
     * 是否必须先改密码：1 必须改 / 0 正常。
     * 初始化管理员、新建账号、被管理员重置密码时置 1，本人改完密码清零；
     * 置 1 期间除改密码与查自己资料以外的接口一律拒绝。
     */
    private Integer mustChangePwd;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
