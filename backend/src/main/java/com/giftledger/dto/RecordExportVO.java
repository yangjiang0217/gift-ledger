package com.giftledger.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

import java.math.BigDecimal;

@Data
public class RecordExportVO {

    @ExcelProperty("日期")
    private String recordDate;

    @ExcelProperty("往来对象")
    private String contactName;

    @ExcelProperty("对象地址")
    private String contactAddress;

    @ExcelProperty("记录类型")
    private String recordKind;

    @ExcelProperty("借还类型")
    private String debtSubType;

    @ExcelProperty("方向")
    private String direction;

    @ExcelProperty("事由")
    private String reason;

    @ExcelProperty("类型")
    private String giftCategory;

    @ExcelProperty("金额")
    private BigDecimal amount;

    @ExcelProperty("明细")
    private String giftContent;

    @ExcelProperty("备注")
    private String remark;
}
