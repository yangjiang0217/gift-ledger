package com.giftledger.dto;

import com.alibaba.excel.annotation.ExcelProperty;
import lombok.Data;

/**
 * 导入 Excel 的一行。
 * 列顺序与「导出 Excel」完全一致，因此导出的文件可以直接当模板改完再导回来；
 * 这里按列号绑定，不依赖表头文字，用户改了表头样式也能读。
 */
@Data
public class RecordImportRow {

    /** 日期：yyyy-MM-dd，也兼容 yyyy/M/d 与 Excel 日期单元格 */
    @ExcelProperty(index = 0)
    private String recordDate;

    /** 往来对象姓名 */
    @ExcelProperty(index = 1)
    private String contactName;

    /** 对象地址：同名对象靠地址区分，留空则按空地址匹配 */
    @ExcelProperty(index = 2)
    private String contactAddress;

    /** 记录类型：人情 / 借还，留空按人情 */
    @ExcelProperty(index = 3)
    private String recordKind;

    /** 借还类型：借出 / 收回 / 借入 / 偿还，仅借还有效 */
    @ExcelProperty(index = 4)
    private String debtSubType;

    /** 方向：收到 / 送出，人情必填 */
    @ExcelProperty(index = 5)
    private String direction;

    /** 事由 */
    @ExcelProperty(index = 6)
    private String reason;

    /** 礼品类型：现金 / 微信 / 实物 等 */
    @ExcelProperty(index = 7)
    private String giftCategory;

    /** 金额：可带 ¥ 与千分位，实物可空 */
    @ExcelProperty(index = 8)
    private String amount;

    /** 明细 */
    @ExcelProperty(index = 9)
    private String giftContent;

    /** 备注 */
    @ExcelProperty(index = 10)
    private String remark;
}
