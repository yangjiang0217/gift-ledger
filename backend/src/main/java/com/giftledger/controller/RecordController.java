package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.Result;
import com.giftledger.dto.RecordQuery;
import com.giftledger.dto.RecordSaveRequest;
import com.giftledger.entity.GiftRecord;
import com.giftledger.service.RecordService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/records")
@RequiredArgsConstructor
public class RecordController {

    private final RecordService recordService;

    @GetMapping
    public Result<Page<GiftRecord>> page(RecordQuery query) {
        return Result.ok(recordService.page(query));
    }

    @PostMapping
    public Result<Long> create(@RequestBody RecordSaveRequest request) {
        return Result.ok(recordService.create(request));
    }

    @PutMapping
    public Result<Void> update(@RequestBody RecordSaveRequest request) {
        recordService.update(request);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        recordService.delete(id);
        return Result.ok();
    }
}
