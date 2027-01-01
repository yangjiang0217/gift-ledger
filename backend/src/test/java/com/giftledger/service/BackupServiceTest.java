package com.giftledger.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 备份包内容边界：真实 .env 与 TLS 私钥/证书绝不能进备份包——
 * 这个 zip 会落到手机、网盘，带上它们等于「拿到包即拿到整站」。
 */
class BackupServiceTest {

    private final List<String> entries = new BackupService().backupEntries();

    @Test
    @DisplayName("只带 .env 模板，不带真实 .env")
    void keepsEnvTemplateButNotRealEnv() {
        assertTrue(entries.contains(".env.example"), "应包含 .env.example 模板");
        assertFalse(entries.contains(".env"), "不得包含真实 .env");
    }

    @Test
    @DisplayName("证书与私钥不进备份")
    void excludesCertificateFiles() {
        assertTrue(entries.stream().noneMatch(e -> e.contains("cert/")),
                "不得包含 nginx/cert 下的任何文件");
        assertTrue(entries.stream().noneMatch(e -> e.endsWith(".pem")),
                "不得包含 pem 证书或私钥");
    }

    @Test
    @DisplayName("编排与 nginx 配置照常打包")
    void keepsDeployConfigs() {
        assertTrue(entries.contains("docker-compose.yml"));
        assertTrue(entries.contains("nginx/conf/nginx.conf"));
        assertTrue(entries.contains("nginx/Dockerfile"));
        assertTrue(entries.contains("nginx/start.sh"));
    }

    @Test
    @DisplayName("恢复说明里执行升级脚本的示例必须带 -D 指定库")
    void restoreNotesUpgradeCommandSelectsDatabase() {
        String notes = new BackupService().restoreNotesText();

        // 升级脚本里没有 USE 语句，漏了 -D 会报 No database selected（恢复演练实测踩到过）
        assertTrue(notes.contains("mysql -uroot -p -D gift_ledger < sql/upgrade_xxx.sql"),
                "升级脚本示例必须带 -D gift_ledger");
        assertFalse(notes.contains("mysql -uroot -p < sql/upgrade"),
                "不得出现不带库名的升级命令");
    }

    @Test
    @DisplayName("恢复说明写明导入用整库 dump、证书由容器重建")
    void restoreNotesStateImportAndCertificate() {
        String notes = new BackupService().restoreNotesText();

        assertTrue(notes.contains("mysql -uroot -p < db/gift_ledger.sql"), "导入命令应指向包内 dump");
        assertTrue(notes.contains("无需先建库"), "dump 自带 CREATE DATABASE，要写明不用先建库");
        assertTrue(notes.contains("自动生成一套自签证书"), "证书不随包走，由 nginx 首启生成");
    }
}
