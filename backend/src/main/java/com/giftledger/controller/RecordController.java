package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.common.Result;
import com.giftledger.dto.ImportResultVO;
import com.giftledger.dto.RangeCheckVO;
import com.giftledger.dto.RecordQuery;
import com.giftledger.dto.RecordSaveRequest;
import com.giftledger.entity.GiftRecord;
import com.giftledger.service.RecordImportService;
import com.giftledger.service.RecordService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/records")
@RequiredArgsConstructor
public class RecordController {

    private final RecordImportService recordImportService;
    private final RecordService recordService;

    @GetMapping
    public Result<Page<GiftRecord>> page(RecordQuery query) {
        return Result.ok(recordService.page(query));
    }

    /**
     * 条目区间统计：按“第几条到第几条”汇总，用于和纸质账本核对
     */
    @GetMapping("/range")
    public Result<RangeCheckVO> range(RecordQuery query,
                                      @RequestParam(required = false) Integer startNo,
                                      @RequestParam(required = false) Integer endNo) {
        return Result.ok(recordService.rangeCheck(query, startNo, endNo));
    }

    @PostMapping
    public Result<Long> create(@Valid @RequestBody RecordSaveRequest request) {
        return Result.ok(recordService.create(request));
    }

    @PutMapping
    public Result<Void> update(@Valid @RequestBody RecordSaveRequest request) {
        recordService.update(request);
        return Result.ok();
    }

    /** 记录不删除，只作废/恢复：DELETE 接口已下线 */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        recordService.changeStatus(id, status);
        return Result.ok();
    }

    /**
     * 导入 Excel：一行一笔往来，逐条按手工录入的方式建档与记账
     */
    @PostMapping("/import")
    public Result<ImportResultVO> importExcel(@RequestParam("file") MultipartFile file) throws Exception {
        if (file == null || file.isEmpty()) {
            throw new BizException("请选择要导入的 Excel 文件");
        }
        return Result.ok(recordImportService.importExcel(file.getInputStream(), file.getOriginalFilename()));
    }
}
