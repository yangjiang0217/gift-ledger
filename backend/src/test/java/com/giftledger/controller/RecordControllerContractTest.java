package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.entity.GiftRecord;
import com.giftledger.service.RecordImportService;
import com.giftledger.service.RecordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 往来记录接口的对外契约：分页包装、字段校验、日期严格解析、路径与查询参数类型、业务码透传。
 */
class RecordControllerContractTest {

    private RecordService recordService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        recordService = mock(RecordService.class);
        mvc = MockMvcBuilders.standaloneSetup(new RecordController(mock(RecordImportService.class), recordService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 分页接口返回统一包装() throws Exception {
        GiftRecord rec = new GiftRecord();
        rec.setId(9L);
        rec.setAmount(new BigDecimal("200.00"));
        Page<GiftRecord> page = new Page<>(1, 20);
        page.setTotal(3);
        page.setRecords(List.of(rec));
        when(recordService.page(any())).thenReturn(page);

        mvc.perform(get("/api/records").param("pageNum", "1").param("pageSize", "20"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.records[0].id").value(9));
    }

    @Test
    void 没选对象时返回字段级提示() throws Exception {
        mvc.perform(post("/api/records")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"recordDate\":\"2026-01-05\",\"amount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("请选择往来对象"));

        verify(recordService, org.mockito.Mockito.never()).create(any());
    }

    @Test
    void 不存在的日期不会被悄悄挪成别的日子() throws Exception {
        mvc.perform(post("/api/records")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"contactId\":1,\"recordDate\":\"2026-02-30\",\"amount\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("日期格式不正确，请用 YYYY-MM-DD"));
    }

    @Test
    void 路径id不是数字时提示参数格式() throws Exception {
        mvc.perform(put("/api/records/abc/status").param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("参数「id」格式不正确"));
    }

    @Test
    void 作废接口没带状态时提示缺参数() throws Exception {
        mvc.perform(put("/api/records/12/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("缺少必要参数「status」"));
    }

    @Test
    void 作废成功返回code200() throws Exception {
        mvc.perform(put("/api/records/12/status").param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(recordService).changeStatus(eq(12L), eq(0));
    }

    @Test
    void 业务拒绝的业务码原样透传() throws Exception {
        doThrow(new BizException(400, "这条记录已经作废了"))
                .when(recordService).changeStatus(12L, 0);

        mvc.perform(put("/api/records/12/status").param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("这条记录已经作废了"));
    }

    @Test
    void 导入没带文件时不会落到系统繁忙() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                        .multipart("/api/records/import"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));
    }
}
