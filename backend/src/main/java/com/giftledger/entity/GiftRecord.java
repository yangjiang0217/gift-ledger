package com.giftledger.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 人情往来记录表
 *
 * 可空字段都标了 updateStrategy = ALWAYS：默认策略下 null 字段不写库，
 * 人情改借还要清掉方向/事由/礼品类型、借还改人情要清掉子类型都会失效，
 * 脏值会混进统计与导出文件。
 */
@Data
@TableName("gift_record")
public class GiftRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 关联联系人ID */
    private Long contactId;

    /** 记录类型：gift 人情往来 / debt 借还 */
    private String recordKind;

    /** 借还子类型：lend 借出 / collect 收回 / borrow 借入 / repay 偿还（仅 recordKind=debt） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String debtSubType;

    /** 人情发生日期 */
    private LocalDate recordDate;

    /** 事由：结婚、满月、乔迁、生日、丧事等 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String reason;

    /** 礼品类型：现金、微信、实物、烟酒、请客、其他 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String giftCategory;

    /** 金额（现金类填写，实物可空） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private BigDecimal amount;

    /** 礼品明细：金额或物品名称 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String giftContent;

    /** 人情方向：收到、送出（借还记录为空） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String direction;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 录入人用户ID */
    private Long creatorId;

    /** 状态：1 正常 / 0 已作废。记录不物理删除，作废后不计入统计与导出，可恢复 */
    private Integer status;

    /** 乐观锁版本号 */
    @Version
    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /** 关联联系人姓名（非表字段，列表展示用） */
    @TableField(exist = false)
    private String contactName;

    /** 关联联系人地址（非表字段，重名时用于区分对象） */
    @TableField(exist = false)
    private String contactAddress;
}
