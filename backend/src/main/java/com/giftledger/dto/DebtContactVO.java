package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * 按对象轧出来的借还余额
 */
@Data
public class DebtContactVO {

    private Long contactId;
    private String contactName;
    private String contactAddress;

    /** 他欠我：借出 - 收回 */
    private BigDecimal receivable = BigDecimal.ZERO;

    /** 我欠他：借入 - 偿还 */
    private BigDecimal payable = BigDecimal.ZERO;

    /** 净额：正数他欠我，负数我欠他 */
    private BigDecimal net = BigDecimal.ZERO;

    /** 这个对象的借还笔数 */
    private int count;

    /** 最近一笔的日期，方便判断“这账有多久了” */
    private LocalDate lastDate;
}
