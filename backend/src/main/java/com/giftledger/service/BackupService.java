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
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * 一键备份：mysqldump 导出 + 打包配置模板，流式下载或写盘留档，临时文件即删。
 * 网页下载与定时自动备份共用同一套打包逻辑，产出内容完全一致。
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

    /**
     * 进备份包的配置文件清单。
     * 只带模板不带真值：真实 .env（数据库口令、JWT 密钥）与 TLS 私钥/证书都不进备份包——
     * 这个 zip 会落到手机、网盘，带上它们等于「拿到压缩包即拿到整站」。
     * 恢复所需的取值写在 restore-notes.txt 里，由使用者自己准备。
     */
    public List<String> backupEntries() {
        List<String> files = new ArrayList<>();
        files.add("docker-compose.yml");
        files.add("nginx/conf/nginx.conf");
        files.add("nginx/Dockerfile");
        files.add("nginx/start.sh");
        files.add(".env.example");
        return files;
    }

    /**
     * 生成备份 zip 并写入响应输出流（网页下载）
     */
    public void writeBackup(OutputStream out) {
        PermissionGuard.requireAdmin();
        synchronized (backupLock) {
            writeZip(out);
        }
    }

    /**
     * 生成备份 zip 并写到指定文件（定时自动备份用）。
     * 同一把锁，不会和网页下载同时导出；不走管理员校验，由任务自身触发。
     * 写的是调用方给的临时路径，成功与否由调用方决定是否落成正式文件。
     */
    public void writeBackupToFile(Path dest) {
        synchronized (backupLock) {
            try (OutputStream out = Files.newOutputStream(dest)) {
                writeZip(out);
            } catch (BizException e) {
                throw e;
            } catch (Exception e) {
                log.error("写备份文件失败：{}", dest, e);
                throw new BizException("自动备份失败");
            }
        }
    }

    private void writeZip(OutputStream out) {
        Path tempDir = null;
        try {
            tempDir = Files.createTempDirectory("gift-backup-");
            Path sqlFile = tempDir.resolve("gift_ledger.sql");

            dumpDatabase(sqlFile);

            try (ZipOutputStream zip = new ZipOutputStream(out)) {
                // 数据库 SQL
                addFile(zip, "db/gift_ledger.sql", sqlFile);

                // 配置文件与模板（存在才打入，缺文件不报错）
                for (String rel : backupEntries()) {
                    Path src = Path.of(srcDir, rel);
                    if (Files.exists(src) && !Files.isDirectory(src)) {
                        addFile(zip, "config/" + rel, src);
                    }
                }

                // 备份清单与恢复说明
                addManifest(zip);
                addRestoreNotes(zip);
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

    /**
     * 导出数据库：业务数据全带，登录日志只带空表结构。
     * 登录日志（auth_log）只增不减，全导进去会让每份包一直长大，而它本身不是账本；
     * 但空结构必须留着——恢复后应用照样往这张表写登录记录，表不存在就会一直报错。
     */
    private void dumpDatabase(Path sqlFile) throws Exception {
        List<String> cmd = List.of(
                "mysqldump",
                "--host=" + mysqlHost,
                "--port=" + mysqlPort,
                "--user=" + mysqlUser,
                "--column-statistics=0",
                // 一致性快照：导出一边进行、页面照常可用，不会因为 LOCK TABLES 卡住写入
                "--single-transaction",
                "--ignore-table=" + mysqlDatabase + ".auth_log",
                "--databases", mysqlDatabase);
        runDump(cmd, sqlFile, false);

        // 补 auth_log 的表结构：不带 --databases，只出这一张表的 CREATE TABLE
        List<String> structure = List.of(
                "mysqldump",
                "--host=" + mysqlHost,
                "--port=" + mysqlPort,
                "--user=" + mysqlUser,
                "--column-statistics=0",
                "--no-data",
                mysqlDatabase, "auth_log");
        runDump(structure, sqlFile, true);
    }

    /** 跑一次 mysqldump 把输出写进 sql 文件；append=true 时接在后面（补表结构用） */
    private void runDump(List<String> cmd, Path sqlFile, boolean append) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.environment().put("MYSQL_PWD", mysqlPassword);
        pb.redirectErrorStream(false);

        Process process = pb.start();
        StandardOpenOption[] options = append
                ? new StandardOpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.APPEND}
                : new StandardOpenOption[]{StandardOpenOption.CREATE, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING};
        try (OutputStream sqlOut = Files.newOutputStream(sqlFile, options)) {
            if (append) {
                // 接在主库导出之后：主库那份以 USE 语句结尾，这里再明确一次，避免结构与库对不上
                sqlOut.write(("\nUSE `" + mysqlDatabase + "`;\n").getBytes(StandardCharsets.UTF_8));
            }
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
        String manifest = "人情账本备份\n"
                + "生成时间: " + now + "\n"
                + "数据库: " + mysqlDatabase + "\n"
                + "内容: 数据库结构与数据（业务表全量）、编排与 nginx 配置、环境变量模板（不含真实口令与密钥）\n"
                + "不含: .env 真实配置、TLS 私钥与证书、登录日志 auth_log 的数据（只带它的空表结构）\n"
                + "说明: 恢复需自行准备数据库口令与 JWT 密钥，详见 restore-notes.txt。\n";
        zip.putNextEntry(new ZipEntry("manifest.txt"));
        zip.write(manifest.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /** 恢复说明：备份包不含密钥，靠这份文本把「恢复时要自己准备什么」讲清楚 */
    private void addRestoreNotes(ZipOutputStream zip) throws IOException {
        zip.putNextEntry(new ZipEntry("restore-notes.txt"));
        zip.write(restoreNotesText().getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /** 恢复说明正文（单独取出，便于测试直接断言文案，不必解压备份包） */
    String restoreNotesText() {
        return String.join("\n",
                "人情账本 恢复说明",
                "==================",
                "",
                "本包不含 .env 真实配置，也不含 TLS 私钥与证书。",
                "原因是这个压缩包会落到手机、网盘等地方，带上它们等于「拿到包即拿到整站」。",
                "",
                "一、恢复前要自己准备的三个值",
                "  1. MYSQL_ROOT_PASSWORD  数据库 root 口令。容器首次初始化数据卷时生效，",
                "                          恢复时它同时写进 .env 与 MySQL 实例，两者必须一致。",
                "  2. JWT_SECRET            签名密钥，至少 32 位随机字符（建议 48 位以上）。",
                "                          换新的会让所有已登录会话立即失效，属正常现象。",
                "                          生成方式：openssl rand -base64 32",
                "  3. DOMAIN / SERVER_IP    自签名证书的标识。DOMAIN 填常用访问域名，",
                "                          SERVER_IP 填局域网 IP，二者写进证书 SAN；留空只含 127.0.0.1。",
                "",
                "二、证书不用恢复",
                "  nginx 容器启动时若 ./nginx/cert 下没有 fullchain.pem 与 privkey.pem，会自动生成一套自签证书",
                "  （有效期 10 年）。想指定域名/IP，先填好 .env 里的 DOMAIN / SERVER_IP 再启动。",
                "",
                "三、恢复步骤",
                "  1. 把 config/ 下四个文件按相对路径放好：",
                "       config/docker-compose.yml      -> ./docker-compose.yml",
                "       config/nginx/conf/nginx.conf   -> ./nginx/conf/nginx.conf",
                "       config/nginx/Dockerfile        -> ./nginx/Dockerfile",
                "       config/nginx/start.sh          -> ./nginx/start.sh",
                "  2. 把 config/.env.example 复制为 .env，按第一节填三个值（模板里有注释说明）。",
                "  3. 准备前端产物与后端 jar：本包不含代码产物，从代码仓库构建，或另行备份。",
                "  4. 导入数据库：mysql -uroot -p < db/gift_ledger.sql",
                "     dump 自带 CREATE DATABASE，无需先建库；导入前确认 root 口令与 .env 一致。",
                "  5. 启动：docker compose -f docker-compose.yml -f docker-compose.local.yml up -d",
                "  6. 若备份来自更早的版本，再按顺序执行代码仓库 sql/ 下的 upgrade_*.sql：",
                "       mysql -uroot -p -D gift_ledger < sql/upgrade_xxx.sql",
                "     升级脚本里没有 USE 语句，必须带 -D 指定库，漏了会报 No database selected。",
                "",
                "四、登录日志不在备份内",
                "  db/gift_ledger.sql 里只有 auth_log 的空表结构，没有登录记录。",
                "  这张表只增不减、不是账本内容，放进备份只会让每份包越来越大。",
                "  恢复后表在、数据为空，应用照常往里写，界面「登录记录」标签一开始是空的，属正常。",
                "",
                "五、管理员口令",
                "  账号与口令哈希都在 db/gift_ledger.sql 的 sys_user 表里，恢复后沿用原来口令。",
                "  忘记口令时改库或不恢复该表，改用新初始化的随机口令。",
                "");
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
