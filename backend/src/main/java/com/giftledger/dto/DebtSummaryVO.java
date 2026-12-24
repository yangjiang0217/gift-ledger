package com.giftledger.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 借还汇总：亲友间的钱不记利息、不做逐笔配对，
 * 只按对象把“借出/收回”“借入/偿还”各轧一个余额出来。
 */
@Data
public class DebtSummaryVO {

    /** 应收合计：别人欠我的 */
    private BigDecimal receivable = BigDecimal.ZERO;

    /** 应付合计：我欠别人的 */
    private BigDecimal payable = BigDecimal.ZERO;

    /** 净债权：应收 - 应付，正数是他欠我，负数是我欠他 */
    private BigDecimal net = BigDecimal.ZERO;

    /** 欠我钱的对象数 */
    private int debtorCount;

    /** 我欠钱的对象数 */
    private int creditorCount;

    /** 四类流水各自的累计金额，用于对账 */
    private BigDecimal lendSum = BigDecimal.ZERO;
    private BigDecimal collectSum = BigDecimal.ZERO;
    private BigDecimal borrowSum = BigDecimal.ZERO;
    private BigDecimal repaySum = BigDecimal.ZERO;

    private List<DebtContactVO> contacts;
}
