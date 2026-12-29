package com.giftledger.entity;

import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 往来联系人表
 *
 * 地址与备注可清空，标 updateStrategy = ALWAYS，否则改回空白时旧值还留在库里。
 */
@Data
@TableName("contact")
public class Contact {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 往来对象姓名（允许重名，同名靠地址区分） */
    private String name;

    /** 对方地址（非空字符串；同名对象必须靠地址区分） */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String address;

    /** 备注 */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /** 状态：1 启用 / 0 停用。对象不物理删除，停用后不再出现在选择列表，历史记录照常显示 */
    private Integer status;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
