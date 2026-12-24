package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class ContactStatVO {

    private Long contactId;
    private String contactName;
    private String contactAddress;
    private long count;
    private BigDecimal totalIn = BigDecimal.ZERO;
    private BigDecimal totalOut = BigDecimal.ZERO;
}
