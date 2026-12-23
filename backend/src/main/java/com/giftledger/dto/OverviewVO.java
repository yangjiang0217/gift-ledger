package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class OverviewVO {

    private long totalCount;
    private BigDecimal totalIn = BigDecimal.ZERO;
    private BigDecimal totalOut = BigDecimal.ZERO;
}
