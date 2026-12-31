package com.giftledger.controller;

import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.dto.ContactStatVO;
import com.giftledger.dto.GroupStatVO;
import com.giftledger.dto.OverviewVO;
import com.giftledger.dto.YearStatVO;
import com.giftledger.service.StatsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 统计接口契约：概览的字段名与金额精度、按对象的多 id 透传、
 * 各汇总入口的 limit 默认放空，业务层的拒绝原样返回业务码。
 */
class StatsControllerContractTest {

    private StatsService statsService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        statsService = mock(StatsService.class);
        mvc = MockMvcBuilders.standaloneSetup(new StatsController(statsService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 概览口径字段与金额精度() throws Exception {
        OverviewVO vo = new OverviewVO();
        vo.setTotalCount(3);
        vo.setTotalIn(new BigDecimal("300.00"));
        vo.setTotalOut(new BigDecimal("900.00"));
        vo.setUnknownAmountCount(2);
        when(statsService.overview()).thenReturn(vo);

        mvc.perform(get("/api/stats/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.totalCount").value(3))
                .andExpect(jsonPath("$.data.totalIn").value(300.00))
                .andExpect(jsonPath("$.data.totalOut").value(900.00))
                .andExpect(jsonPath("$.data.unknownAmountCount").value(2));
    }

    @Test
    void 按对象查可以一次带多个id() throws Exception {
        when(statsService.byContact(any(), any())).thenReturn(List.of(new ContactStatVO()));

        mvc.perform(get("/api/stats/by-contact").param("ids", "3", "5").param("limit", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        verify(statsService).byContact(eq(2), eq(List.of(3L, 5L)));
    }

    @Test
    void 不带条件时limit放空交给业务层取默认值() throws Exception {
        when(statsService.byReason(isNull())).thenReturn(List.of(new GroupStatVO()));
        when(statsService.byCategory(isNull())).thenReturn(List.of(new GroupStatVO()));
        when(statsService.byContact(isNull(), isNull())).thenReturn(List.of(new ContactStatVO()));

        mvc.perform(get("/api/stats/by-reason")).andExpect(status().isOk());
        mvc.perform(get("/api/stats/by-category")).andExpect(status().isOk());
        mvc.perform(get("/api/stats/by-contact")).andExpect(status().isOk());

        verify(statsService).byReason((Integer) isNull());
        verify(statsService).byCategory((Integer) isNull());
        verify(statsService).byContact(isNull(), isNull());
    }

    @Test
    void 按年与按月各走各的入口() throws Exception {
        when(statsService.byYear()).thenReturn(List.of(new YearStatVO()));

        mvc.perform(get("/api/stats/by-year"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));
        mvc.perform(get("/api/stats/by-month")).andExpect(status().isOk());

        verify(statsService).byYear();
        verify(statsService).byMonth();
    }

    @Test
    void ids写错时给的是参数格式提示() throws Exception {
        mvc.perform(get("/api/stats/by-contact").param("ids", "abc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    void 业务层的拒绝原样返回业务码() throws Exception {
        when(statsService.overview()).thenThrow(new BizException(403, "无权查看统计"));

        mvc.perform(get("/api/stats/overview"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权查看统计"));
    }
}
