package com.giftledger.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import lombok.Data;

import java.time.LocalDate;

@Data
public class RecordQuery {

    private long pageNum = 1;
    private long pageSize = 20;

    private Long contactId;

    /** 记录类型：gift 人情往来 / debt 借还；为空不限 */
    private String recordKind;

    /** 借还子类型：lend / collect / borrow / repay */
    private String debtSubType;
    private String direction;
    private String reason;
    private String keyword;

    /** 是否连已作废的一起查，默认不查 */
    private Boolean includeVoided = false;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
}
