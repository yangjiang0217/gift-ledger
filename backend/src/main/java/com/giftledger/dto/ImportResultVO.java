package com.giftledger.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 导入 Excel 的结果：两阶段——先整表校验，全部合格才落库；这里回传总数、成功数、哪几行不合格
 */
@Data
public class ImportResultVO {

    /** 读取到的非空行数 */
    private int totalRows;

    /** 成功写入的记录数 */
    private int createdRecords;

    /** 本次新建的往来对象数 */
    private int createdContacts;

    /** 复用的已有对象数 */
    private int reusedContacts;

    /** 失败行数 */
    private int failedRows;
    /** 其中跟库里或本表重复、被拦下的行数 */
    private int duplicateRows;
    /** 整批被拦下：校验发现有不合格的行，一行都没写 */
    private boolean aborted;

    /** 失败明细，最多回传 200 条 */
    private List<Failure> failures = new ArrayList<>();

    @Data
    public static class Failure {

        /** Excel 里的真实行号（表头是第 1 行，数据从第 2 行开始） */
        private int rowNo;

        private String message;

        public Failure() {
        }

        public Failure(int rowNo, String message) {
            this.rowNo = rowNo;
            this.message = message;
        }
    }
}
