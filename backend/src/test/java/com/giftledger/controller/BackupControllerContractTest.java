package com.giftledger.controller;

import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.UserContext;
import com.giftledger.service.BackupService;
import com.giftledger.service.OpLogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.io.OutputStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 备份下载接口契约：整库数据只有管理员能拿，
 * 权限校验必须在写响应头之前完成（否则会先漏出下载文件名再报错），
 * 下完必须留痕。
 */
class BackupControllerContractTest {

    private BackupService backupService;
    private OpLogService opLogService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        backupService = mock(BackupService.class);
        opLogService = mock(OpLogService.class);
        mvc = MockMvcBuilders.standaloneSetup(new BackupController(backupService, opLogService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void 管理员下载得到zip并且文件名带时间戳() throws Exception {
        UserContext.set(new CurrentUser(1L, "admin", "admin"));
        doAnswer(inv -> {
            OutputStream out = inv.getArgument(0);
            out.write(new byte[]{'P', 'K', 1, 2});
            return null;
        }).when(backupService).writeBackup(any());

        MockHttpServletResponse res = mvc.perform(get("/api/backup/download"))
                .andExpect(status().isOk())
                .andReturn().getResponse();

        // 控制器还设了字符编码，contentType 会带 charset 后缀，按前缀断言
        assertTrue(res.getContentType().startsWith("application/zip"), res.getContentType());
        String cd = res.getHeader("Content-Disposition");
        assertTrue(cd.matches("attachment; filename=backup_\\d{8}_\\d{6}\\.zip"), cd);
        assertEquals(4, res.getContentAsByteArray().length);
    }

    @Test
    void 下载完要记一条备份留痕() throws Exception {
        UserContext.set(new CurrentUser(1L, "admin", "admin"));

        mvc.perform(get("/api/backup/download")).andExpect(status().isOk());

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(org.mockito.ArgumentMatchers.eq(OpLogService.BACKUP_DOWNLOAD),
                org.mockito.ArgumentMatchers.eq("BACKUP"), isNull(), detail.capture());
        assertEquals("下载一键备份包（数据库 + 配置）", detail.getValue());
    }

    @Test
    void 没登录时回401而且不写文件不记日志() throws Exception {
        MockHttpServletResponse res = mvc.perform(get("/api/backup/download"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("未登录或登录已过期"))
                .andReturn().getResponse();

        // 校验在写头之前：不能出现下载文件名
        assertEquals(null, res.getHeader("Content-Disposition"));
        verify(backupService, never()).writeBackup(any());
        verify(opLogService, never()).record(any(), any(), any(), any());
    }

    @Test
    void 非管理员回403而且不写文件不记日志() throws Exception {
        UserContext.set(new CurrentUser(2L, "luru", "normal"));

        MockHttpServletResponse res = mvc.perform(get("/api/backup/download"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(403))
                .andExpect(jsonPath("$.message").value("无权执行该操作"))
                .andReturn().getResponse();

        assertEquals(null, res.getHeader("Content-Disposition"));
        verify(backupService, never()).writeBackup(any());
    }
}
