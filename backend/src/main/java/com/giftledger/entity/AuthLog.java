package com.giftledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 登录日志：谁在什么时候尝试登录，成没成功。
 * 单独一张表，因为它只增不减、且不进备份包，不该和业务痕迹混在一起。
 */
@Data
@TableName("auth_log")
public class AuthLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 登录用户ID，登录失败时为空 */
    private Long userId;

    /** 尝试登录的账号，登录失败时也记下来，事后能看出被谁试过 */
    private String username;

    /** 用户姓名，按当时的值留存 */
    private String realName;

    /** 操作编码：AUTH_LOGIN / AUTH_LOGIN_FAIL / AUTH_LOGIN_LOCK */
    private String action;

    /** 中文详情，直接给人看 */
    private String detail;

    /** 来源IP */
    private String ip;

    /** 结果：1 成功 / 0 失败 */
    private Integer result;

    private LocalDateTime createdAt;
}
