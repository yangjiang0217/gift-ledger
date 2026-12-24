package com.giftledger.controller;

import com.giftledger.security.PermissionGuard;
import com.giftledger.service.BackupService;
import com.giftledger.service.OpLogService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@RestController
@RequestMapping("/api/backup")
@RequiredArgsConstructor
public class BackupController {

    private final BackupService backupService;
    private final OpLogService opLogService;

    @GetMapping("/download")
    public void download(HttpServletResponse response) throws Exception {
        // 备份包含数据库、配置与证书私钥，仅管理员可下载；校验必须在写响应头之前完成
        PermissionGuard.requireAdmin();

        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String fileName = URLEncoder.encode("backup_" + now, StandardCharsets.UTF_8).replaceAll("\\+", "%20");

        response.setContentType("application/zip");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + fileName + ".zip");

        backupService.writeBackup(response.getOutputStream());
        // 备份包含数据库与证书私钥，是谁下载的必须留痕
        opLogService.record(OpLogService.BACKUP_DOWNLOAD, "BACKUP", null, "下载一键备份包（数据库 + 配置 + 证书）");
    }
}
