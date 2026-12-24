package com.giftledger.dto;

import com.giftledger.entity.GiftRecord;
import lombok.Data;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

/**
 * 条目区间统计：按“第几条到第几条”汇总，用来和纸质账本逐段核对。
 * 编号顺序与纸本一致——按发生日期从早到晚、同日按 id 从早到晚。
 */
@Data
public class RangeCheckVO {

    /** 当前筛选条件下一共有多少条（决定序号上限） */
    private Long totalNo;

    /** 实际生效的起止序号（超出范围的会被裁剪到有效区间） */
    private Integer startNo;
    private Integer endNo;

    /** 区间内笔数 */
    private Integer count;

    private Integer inCount;
    private BigDecimal inSum = BigDecimal.ZERO;

    private Integer outCount;
    private BigDecimal outSum = BigDecimal.ZERO;

    /** 金额不详（实物等没写钱）的笔数 */
    private Integer unknownCount;

    /** 区间明细，按纸本顺序排列 */
    private List<GiftRecord> records = new ArrayList<>();
}
