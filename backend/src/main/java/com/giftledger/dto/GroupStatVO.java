package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 通用分组统计：按事由、按类型等有限维度汇总，不随对象数量增长。
 */
@Data
public class GroupStatVO {

    private String name;
    private long count;
    private BigDecimal totalIn = BigDecimal.ZERO;
    private BigDecimal totalOut = BigDecimal.ZERO;
}
