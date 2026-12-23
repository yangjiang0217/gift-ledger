package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class MonthStatVO {

    private String month;
    private long count;
    private BigDecimal totalIn = BigDecimal.ZERO;
    private BigDecimal totalOut = BigDecimal.ZERO;
}
