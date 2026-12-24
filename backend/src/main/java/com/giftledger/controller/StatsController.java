package com.giftledger.controller;

import com.giftledger.common.Result;
import com.giftledger.dto.ContactStatVO;
import com.giftledger.dto.MonthStatVO;
import com.giftledger.dto.OverviewVO;
import com.giftledger.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/stats")
@RequiredArgsConstructor
public class StatsController {

    private final StatsService statsService;

    @GetMapping("/overview")
    public Result<OverviewVO> overview() {
        return Result.ok(statsService.overview());
    }

    @GetMapping("/by-contact")
    public Result<List<ContactStatVO>> byContact(
            @RequestParam(required = false) Integer limit,
            @RequestParam(required = false) List<Long> ids) {
        return Result.ok(statsService.byContact(limit, ids));
    }

    @GetMapping("/by-month")
    public Result<List<MonthStatVO>> byMonth() {
        return Result.ok(statsService.byMonth());
    }
}
