package com.giftledger.controller;

import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.dto.RecordExportVO;
import com.giftledger.dto.RecordQuery;
import com.giftledger.service.RecordService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 导出接口契约：回的确实是 xlsx（不是 JSON），文件名给老浏览器留 ASCII 兜底、
 * 中文真名走 RFC 5987；一条都没有也照样出文件，不能变成空响应。
 */
class ExportControllerContractTest {

    private RecordService recordService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        recordService = mock(RecordService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ExportController(recordService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    private RecordExportVO row() {
        RecordExportVO vo = new RecordExportVO();
        vo.setRecordDate("2026-02-01");
        vo.setContactName("李四");
        vo.setDirection("收到");
        vo.setAmount(new BigDecimal("800.00"));
        return vo;
    }

    @Test
    void 导出回的是xlsx并且文件名两种写法都给() throws Exception {
        when(recordService.exportList(any())).thenReturn(List.of(row()));

        MockHttpServletResponse res = mvc.perform(get("/api/records/export"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        // 控制器还设了字符编码，contentType 会带 charset 后缀，按前缀断言
        assertTrue(res.getContentType()
                        .startsWith("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
                res.getContentType());
        String cd = res.getHeader("Content-Disposition");
        assertTrue(cd.startsWith("attachment; filename=records.xlsx;"), cd);
        assertTrue(cd.contains("filename*=UTF-8''"), cd);
        // xlsx 就是个 zip：头两字节是 PK
        assertEquals('P', res.getContentAsByteArray()[0]);
        assertEquals('K', res.getContentAsByteArray()[1]);
    }

    @Test
    void 一条都没有也照样出文件() throws Exception {
        when(recordService.exportList(any())).thenReturn(List.of());

        MockHttpServletResponse res = mvc.perform(get("/api/records/export"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        assertTrue(res.getContentAsByteArray().length > 0);
    }

    @Test
    void 筛选条件照原样带进业务层() throws Exception {
        when(recordService.exportList(any())).thenReturn(List.of());

        mvc.perform(get("/api/records/export")
                        .param("keyword", "王")
                        .param("direction", "收到")
                        .param("startDate", "2026-01-01")
                        .param("endDate", "2026-02-01"))
                .andExpect(status().isOk());

        ArgumentCaptor<RecordQuery> captor = ArgumentCaptor.forClass(RecordQuery.class);
        verify(recordService).exportList(captor.capture());
        assertEquals("王", captor.getValue().getKeyword());
        assertEquals("收到", captor.getValue().getDirection());
    }

    @Test
    void 日期写错时说清是日期问题而不是系统繁忙() throws Exception {
        mvc.perform(get("/api/records/export").param("startDate", "2026/01/01"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("日期格式不正确，请用 YYYY-MM-DD"));
    }

    @Test
    void 业务层拒绝时回业务码而不是半个文件() throws Exception {
        when(recordService.exportList(any())).thenThrow(new BizException(403, "只读用户无权导出"));

        mvc.perform(get("/api/records/export"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("只读用户无权导出"));
    }
}
