package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 按年汇总：一年一行，用来对比每年的收送规模。
 */
@Data
public class YearStatVO {

    private String year;
    private long count;
    private BigDecimal totalIn = BigDecimal.ZERO;
    private BigDecimal totalOut = BigDecimal.ZERO;
}
