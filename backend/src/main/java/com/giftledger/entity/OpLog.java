package com.giftledger.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 操作日志：谁在什么时候对什么做了什么，成功还是失败
 */
@Data
@TableName("op_log")
public class OpLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 操作人用户ID，登录失败时为空 */
    private Long userId;

    /** 操作人账号，登录失败时为尝试登录的账号 */
    private String username;

    /** 操作人姓名，方便直接看，账号已改名时以这里的历史值为准 */
    private String realName;

    /** 操作编码：AUTH_LOGIN / RECORD_CREATE 等，前端映射成中文 */
    private String action;

    /** 操作对象类型：RECORD / CONTACT / USER / AUTH / BACKUP */
    private String targetType;

    /** 操作对象ID，没有具体对象时为空 */
    private Long targetId;

    /** 中文详情，直接给人看 */
    private String detail;

    /** 来源IP */
    private String ip;

    /** 结果：1 成功 / 0 失败 */
    private Integer result;

    private LocalDateTime createdAt;
}
