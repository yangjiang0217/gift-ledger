package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.Result;
import com.giftledger.dto.DebtSummaryVO;
import com.giftledger.dto.RecordQuery;
import com.giftledger.entity.GiftRecord;
import com.giftledger.service.DebtService;
import com.giftledger.service.RecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 借还：流水分页走记录表（recordKind=debt），余额另算一份汇总。
 * 只读接口，录入/编辑/作废仍走 /api/records 那一套，日志与权限不用重复做。
 */
@RestController
@RequestMapping("/api/debts")
@RequiredArgsConstructor
public class DebtController {

    private final DebtService debtService;
    private final RecordService recordService;

    @GetMapping
    public Result<Page<GiftRecord>> page(RecordQuery query) {
        query.setRecordKind(RecordService.KIND_DEBT);
        return Result.ok(recordService.page(query));
    }

    /** 应收/应付/净债权 + 按对象的余额明细 */
    @GetMapping("/summary")
    public Result<DebtSummaryVO> summary() {
        return Result.ok(debtService.summary());
    }
}
