package com.giftledger.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.OptBoolean;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

@Data
public class RecordSaveRequest {

    /** 编辑时必填，新增可空 */
    private Long id;

    @NotNull(message = "请选择往来对象")
    private Long contactId;

    /** 日期格式写死 yyyy-MM-dd，且不许宽松解析：Jackson 默认会把 2026-02-30 悄悄改成 2026-02-28，账就记错天了。
     *  pattern 里用 uuuu 而不是 yyyy：严格模式下 yyyy 是「纪元年份」，缺纪元字段会解析失败，连正常日期都收不下。 */
    @NotNull(message = "请选择日期")
    @JsonFormat(pattern = "uuuu-MM-dd", lenient = OptBoolean.FALSE)
    private LocalDate recordDate;

    private String reason;

    private String giftCategory;

    private BigDecimal amount;

    private String giftContent;

    /** 记录类型：gift 人情往来 / debt 借还，默认 gift */
    private String recordKind;

    /** 借还子类型：lend 借出 / collect 收回 / borrow 借入 / repay 偿还 */
    private String debtSubType;

    /** 人情方向：收到、送出（借还记录不填） */
    private String direction;

    private String remark;

    /** 乐观锁版本号，编辑时必填 */
    private Integer version;
}
