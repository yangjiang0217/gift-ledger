package com.giftledger.service;

import com.giftledger.common.BizException;
import com.giftledger.security.PermissionGuard;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 一键备份：mysqldump 导出 + 打包配置/证书，流式下载，临时文件即删
 */
@Slf4j
@Service
public class BackupService {

    @Value("${backup.src-dir:.}")
    private String srcDir;

    @Value("${MYSQL_HOST:127.0.0.1}")
    private String mysqlHost;

    @Value("${MYSQL_PORT:3306}")
    private String mysqlPort;

    @Value("${MYSQL_USER:root}")
    private String mysqlUser;

    @Value("${MYSQL_ROOT_PASSWORD:}")
    private String mysqlPassword;

    @Value("${MYSQL_DATABASE:gift_ledger}")
    private String mysqlDatabase;

    /** 防重入：同一时刻只允许一个备份任务 */
    private final Object backupLock = new Object();

    public List<String> backupEntries() {
        List<String> files = new ArrayList<>();
        files.add("docker-compose.yml");
        files.add("nginx/conf/nginx.conf");
        files.add("nginx/Dockerfile");
        files.add("nginx/start.sh");
        files.add(".env");
        files.add("nginx/cert/fullchain.pem");
        files.add("nginx/cert/privkey.pem");
        return files;
    }

    /**
     * 生成备份 zip 并写入响应输出流
     */
    public void writeBackup(OutputStream out) {
        PermissionGuard.requireAdmin();

        synchronized (backupLock) {
            Path tempDir = null;
            try {
                tempDir = Files.createTempDirectory("gift-backup-");
                Path sqlFile = tempDir.resolve("gift_ledger.sql");

                dumpDatabase(sqlFile);

                try (ZipOutputStream zip = new ZipOutputStream(out)) {
                    // 数据库 SQL
                    addFile(zip, "db/gift_ledger.sql", sqlFile);

                    // 配置与证书（存在才打入）
                    for (String rel : backupEntries()) {
                        Path src = Path.of(srcDir, rel);
                        if (Files.exists(src) && !Files.isDirectory(src)) {
                            addFile(zip, "config/" + rel, src);
                        }
                    }

                    // 备份清单
                    addManifest(zip);
                }
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                log.error("生成备份失败", e);
                throw new BizException("备份生成失败，请稍后再试");
            } finally {
                if (tempDir != null) {
                    deleteQuietly(tempDir);
                }
            }
        }
    }

    private void dumpDatabase(Path sqlFile) throws Exception {
        List<String> cmd = List.of(
                "mysqldump",
                "--host=" + mysqlHost,
                "--port=" + mysqlPort,
                "--user=" + mysqlUser,
                "--column-statistics=0",
                "--databases", mysqlDatabase);

        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.environment().put("MYSQL_PWD", mysqlPassword);
        pb.redirectErrorStream(false);

        Process process = pb.start();
        try (OutputStream sqlOut = Files.newOutputStream(sqlFile)) {
            process.getInputStream().transferTo(sqlOut);
        }
        int code = process.waitFor();
        if (code != 0) {
            String err = new String(process.getErrorStream().readAllBytes());
            log.error("mysqldump 退出码 {}，错误：{}", code, err);
            throw new BizException("数据库导出失败");
        }
    }

    private void addFile(ZipOutputStream zip, String entryName, Path src) throws IOException {
        zip.putNextEntry(new ZipEntry(entryName));
        Files.copy(src, zip);
        zip.closeEntry();
    }

    private void addManifest(ZipOutputStream zip) throws IOException {
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        String manifest = "人情账本备份\n生成时间: " + now + "\n数据库: " + mysqlDatabase + "\n说明: 含数据库结构与数据、配置文件、证书；请妥善离线保管。\n";
        zip.putNextEntry(new ZipEntry("manifest.txt"));
        zip.write(manifest.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private void deleteQuietly(Path dir) {
        try {
            if (Files.exists(dir)) {
                Files.walk(dir)
                        .sorted((a, b) -> b.compareTo(a))
                        .forEach(p -> {
                            try {
                                Files.deleteIfExists(p);
                            } catch (IOException ignored) {
                            }
                        });
            }
        } catch (Exception ignored) {
        }
    }
}
