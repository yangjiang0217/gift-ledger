package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.Result;
import com.giftledger.entity.AuthLog;
import com.giftledger.entity.OpLog;
import com.giftledger.service.AuthLogService;
import com.giftledger.service.OpLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 日志查询，仅管理员。
 * 业务操作（op_log，进备份包）与登录记录（auth_log，不进备份包）分两个接口取，
 * 界面也分成两个标签，各查各的，避免登录流水把业务痕迹淹了。
 */
@RestController
@RequestMapping("/api/logs")
@RequiredArgsConstructor
public class LogController {

    private final OpLogService opLogService;
    private final AuthLogService authLogService;

    /** 业务操作日志 */
    @GetMapping
    public Result<Page<OpLog>> page(@RequestParam(defaultValue = "1") int pageNum,
                                    @RequestParam(defaultValue = "20") int pageSize,
                                    @RequestParam(required = false) String keyword,
                                    @RequestParam(required = false) String action,
                                    @RequestParam(required = false) String startDate,
                                    @RequestParam(required = false) String endDate) {
        return Result.ok(opLogService.page(pageNum, pageSize, keyword, action, startDate, endDate));
    }

    /** 登录记录 */
    @GetMapping("/auth")
    public Result<Page<AuthLog>> authPage(@RequestParam(defaultValue = "1") int pageNum,
                                          @RequestParam(defaultValue = "20") int pageSize,
                                          @RequestParam(required = false) String keyword,
                                          @RequestParam(required = false) String action,
                                          @RequestParam(required = false) String startDate,
                                          @RequestParam(required = false) String endDate) {
        return Result.ok(authLogService.page(pageNum, pageSize, keyword, action, startDate, endDate));
    }
}
