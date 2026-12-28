package com.giftledger.controller;

import com.giftledger.common.Result;
import com.giftledger.dto.ContactStatVO;
import com.giftledger.dto.GroupStatVO;
import com.giftledger.dto.MonthStatVO;
import com.giftledger.dto.OverviewVO;
import com.giftledger.dto.YearStatVO;
import com.giftledger.service.StatsService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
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

    /** 按事由汇总：对象会越攒越多，事由是有限维度 */
    @GetMapping("/by-reason")
    public Result<List<GroupStatVO>> byReason(@RequestParam(required = false) Integer limit) {
        return Result.ok(statsService.byReason(limit));
    }

    @GetMapping("/by-category")
    public Result<List<GroupStatVO>> byCategory(@RequestParam(required = false) Integer limit) {
        return Result.ok(statsService.byCategory(limit));
    }

    @GetMapping("/by-month")
    public Result<List<MonthStatVO>> byMonth() {
        return Result.ok(statsService.byMonth());
    }

    /** 按年汇总 */
    @GetMapping("/by-year")
    public Result<List<YearStatVO>> byYear() {
        return Result.ok(statsService.byYear());
    }
}
