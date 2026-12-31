package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.entity.AuthLog;
import com.giftledger.entity.OpLog;
import com.giftledger.service.AuthLogService;
import com.giftledger.service.OpLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 日志接口契约：业务日志与登录日志两个入口各查各的表，分页默认值不能丢，
 * 查询条件按顺序透传给业务层（界面搜索框的口径就落在这里）。
 */
class LogControllerContractTest {

    private OpLogService opLogService;
    private AuthLogService authLogService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        opLogService = mock(OpLogService.class);
        authLogService = mock(AuthLogService.class);
        mvc = MockMvcBuilders.standaloneSetup(new LogController(opLogService, authLogService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 业务日志不带参数时用默认分页() throws Exception {
        when(opLogService.page(anyInt(), anyInt(), isNull(), isNull(), isNull(), isNull()))
                .thenReturn(new Page<OpLog>(1, 20));

        mvc.perform(get("/api/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(opLogService).page(eq(1), eq(20), isNull(), isNull(), isNull(), isNull());
    }

    @Test
    void 业务日志查询条件按顺序透传() throws Exception {
        when(opLogService.page(anyInt(), anyInt(), anyString(), anyString(), anyString(), isNull()))
                .thenReturn(new Page<OpLog>(2, 10));

        mvc.perform(get("/api/logs")
                        .param("pageNum", "2")
                        .param("pageSize", "10")
                        .param("keyword", "张三")
                        .param("action", "修改")
                        .param("startDate", "2026-01-01"))
                .andExpect(status().isOk());

        verify(opLogService).page(eq(2), eq(10), eq("张三"), eq("修改"), eq("2026-01-01"), isNull());
    }

    @Test
    void 登录日志走另一个接口() throws Exception {
        when(authLogService.page(anyInt(), anyInt(), anyString(), isNull(), isNull(), isNull()))
                .thenReturn(new Page<AuthLog>(1, 20));

        mvc.perform(get("/api/logs/auth").param("keyword", "admin"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(authLogService).page(eq(1), eq(20), eq("admin"), isNull(), isNull(), isNull());
    }

    @Test
    void 业务层的拒绝原样返回业务码() throws Exception {
        when(opLogService.page(anyInt(), anyInt(), isNull(), isNull(), isNull(), isNull()))
                .thenThrow(new BizException(403, "无权查看日志"));

        mvc.perform(get("/api/logs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权查看日志"));
    }
}
