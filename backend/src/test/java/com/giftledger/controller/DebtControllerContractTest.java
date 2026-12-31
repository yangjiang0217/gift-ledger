package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.dto.DebtSummaryVO;
import com.giftledger.dto.RecordQuery;
import com.giftledger.entity.GiftRecord;
import com.giftledger.service.DebtService;
import com.giftledger.service.RecordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 借还接口契约：流水一律限定在借还这一侧（前端就算传 recordKind=gift 也不能串到人情记录），
 * 汇总单独一个入口，业务层的拒绝原样返回业务码。
 */
class DebtControllerContractTest {

    private DebtService debtService;
    private RecordService recordService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        debtService = mock(DebtService.class);
        recordService = mock(RecordService.class);
        mvc = MockMvcBuilders.standaloneSetup(new DebtController(debtService, recordService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 流水接口强制只查借还() throws Exception {
        Page<GiftRecord> page = new Page<>(1, 20);
        page.setTotal(2);
        when(recordService.page(any())).thenReturn(page);

        mvc.perform(get("/api/debts").param("recordKind", "gift"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));

        ArgumentCaptor<RecordQuery> captor = ArgumentCaptor.forClass(RecordQuery.class);
        verify(recordService).page(captor.capture());
        assertEquals(RecordService.KIND_DEBT, captor.getValue().getRecordKind());
    }

    @Test
    void 筛选条件照原样带进业务层() throws Exception {
        when(recordService.page(any())).thenReturn(new Page<GiftRecord>(1, 20));

        mvc.perform(get("/api/debts")
                        .param("keyword", "王")
                        .param("debtSubType", "lend")
                        .param("contactId", "3")
                        .param("includeVoided", "true"))
                .andExpect(status().isOk());

        ArgumentCaptor<RecordQuery> captor = ArgumentCaptor.forClass(RecordQuery.class);
        verify(recordService).page(captor.capture());
        RecordQuery q = captor.getValue();
        assertEquals("王", q.getKeyword());
        assertEquals("lend", q.getDebtSubType());
        assertEquals(3L, q.getContactId());
        assertEquals(Boolean.TRUE, q.getIncludeVoided());
    }

    @Test
    void 汇总接口返回应收应付与按对象的余额() throws Exception {
        DebtSummaryVO vo = new DebtSummaryVO();
        when(debtService.summary()).thenReturn(vo);

        mvc.perform(get("/api/debts/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").exists());
    }

    @Test
    void 日期格式不对时说清是日期问题() throws Exception {
        mvc.perform(get("/api/debts").param("startDate", "2026/01/01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("日期格式不正确，请用 YYYY-MM-DD"));
    }

    @Test
    void 业务层的拒绝原样返回业务码() throws Exception {
        when(debtService.summary()).thenThrow(new BizException(403, "无权查看"));

        mvc.perform(get("/api/debts/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权查看"));
    }

    @Test
    void 分页包装照统一格式给出() throws Exception {
        GiftRecord rec = new GiftRecord();
        rec.setId(9L);
        Page<GiftRecord> page = new Page<>(1, 20);
        page.setTotal(1);
        page.setRecords(List.of(rec));
        when(recordService.page(any())).thenReturn(page);

        mvc.perform(get("/api/debts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.records[0].id").value(9));
    }
}
