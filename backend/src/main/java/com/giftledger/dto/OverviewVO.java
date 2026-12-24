package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class OverviewVO {

    private long totalCount;
    private BigDecimal totalIn = BigDecimal.ZERO;
    private BigDecimal totalOut = BigDecimal.ZERO;

    /** 没有填金额的记录数（送的是实物、价钱不清楚），金额合计里不含它们 */
    private long unknownAmountCount;
}
