package com.giftledger.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowCallbackHandler;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 数据变化才留档的自动备份。
 *
 * <p>定时任务只做「检查」，不做「每天一份」：按业务表的 CHECKSUM 算一个指纹，
 * 与上次真正留档时的指纹比，一样就什么都不产生——不建文件、不占磁盘。
 * 只有数据确实变了，才调 {@link BackupService} 导出一次，产物落宿主机 backup/auto。
 *
 * <p>为什么算校验和而不是在写接口里打脏标记：写接口散落在各处，将来新增功能漏埋一处，
 * 结果就是这条数据永远不进备份，而且没有任何报错。校验和是外挂式观测，加表也能自动纳入。
 *
 * <p>op_log 不参与指纹：它是操作流水，每次登录、每次增删改都往里写，
 * 算进来会让「数据无变化」永远不成立，备份等于变回每天一份。
 */
@Slf4j
@Service
public class AutoBackupService {

    /**
     * 文件名要带秒：同一分钟内连着改两次数据时，只到分钟会把前一份覆盖掉，
     * 等于悄悄丢了一份备份。
     */
    private static final DateTimeFormatter STAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");
    private static final String FP_FILE = ".fingerprint";
    private static final String PREFIX = "auto_";
    private static final String SUFFIX = ".zip";
    /** 表名只允许字母数字下划线，配置写错时直接报错，不拼进 SQL */
    private static final Pattern TABLE_NAME = Pattern.compile("^[A-Za-z0-9_]+$");

    private final BackupService backupService;
    private final JdbcTemplate jdbcTemplate;

    @Value("${app.auto-backup.enabled:true}")
    private boolean enabled;

    @Value("${app.auto-backup.dir:/backup-out/auto}")
    private String dir;

    @Value("${app.auto-backup.keep:30}")
    private int keep;

    @Value("${app.auto-backup.tables:gift_record,contact,sys_user}")
    private String tables;

    @Value("${MYSQL_DATABASE:gift_ledger}")
    private String database;

    public AutoBackupService(DataSource dataSource, BackupService backupService) {
        this.backupService = backupService;
        this.jdbcTemplate = new JdbcTemplate(dataSource);
    }

    /** 每天凌晨 3 点检查一次，时间与开关都在 application.yml 的 app.auto-backup 下 */
    @Scheduled(cron = "${app.auto-backup.cron:0 0 3 * * *}")
    public void scheduled() {
        if (!enabled) {
            log.debug("自动备份已关闭（app.auto-backup.enabled=false）");
            return;
        }
        try {
            runIfChanged();
        } catch (Exception e) {
            // 任务内部吞异常：备份失败不该把调度线程搞挂，指纹不更新，下次还会重试
            log.error("自动备份失败，本次未留档，下次检查会重试", e);
        }
    }

    /**
     * 数据有变化才留档。返回 true 表示本次真的生成了一份备份。
     */
    public boolean runIfChanged() throws IOException {
        Path base = Path.of(dir);
        Files.createDirectories(base);

        String fingerprint = fingerprint();
        if (fingerprint == null) {
            // 表名配置全被过滤掉、或校验和取不到时，不能当成「每次都有变化」天天备份
            log.warn("自动备份：取不到数据指纹（检查 app.auto-backup.tables 配置），本次跳过");
            return false;
        }
        String last = readFingerprint(base);
        if (fingerprint.equals(last) && countBackups(base) > 0) {
            log.info("自动备份：数据无变化（指纹 {}），不产生备份", shortFingerprint(fingerprint));
            return false;
        }

        String stamp = LocalDateTime.now().format(STAMP);
        Path tmp = base.resolve(PREFIX + stamp + SUFFIX + ".tmp");
        Path dest = base.resolve(PREFIX + stamp + SUFFIX);
        try {
            backupService.writeBackupToFile(tmp);
            Files.move(tmp, dest, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(tmp);
        }

        writeFingerprint(base, fingerprint);
        // 先把超额的删掉再打日志：哪怕取文件大小失败，也不能让滚动清理被跳过
        prune(base);
        long size = -1;
        try {
            size = Files.size(dest);
        } catch (IOException ignored) {
            // 取不到大小只是日志里少个数字，不影响这次留档
        }
        log.info("自动备份：数据有变化，已留档 {}（{} 字节）", dest.getFileName(), size);
        return true;
    }

    /**
     * 业务表校验和指纹。CHECKSUM TABLE 对 InnoDB 是实时全表校验，
     * 增、改、删任意一行都会让指纹变；只读不改不会。
     * 包可见是为了让测试能直接替换指纹，不必连库。
     */
    String fingerprint() {
        List<String> cols = existingTables(tableList());
        if (cols.isEmpty()) {
            return null;
        }
        String sql = "CHECKSUM TABLE " + String.join(", ", cols);
        StringBuilder sb = new StringBuilder();
        RowCallbackHandler handler = rs -> {
            sb.append(rs.getString(1)).append('=').append(rs.getString(2)).append(';');
        };
        jdbcTemplate.query(sql, handler);
        String raw = sb.toString();
        if (raw.isEmpty()) {
            return null;
        }
        return md5(raw);
    }

    /**
     * 先按 information_schema 过滤掉不存在的表。
     * 否则配置里留了一个改过名或删掉的表名，CHECKSUM TABLE 会直接报错，
     * 自动备份从此每天都失败、只剩一条错误日志，而人还不容易发现。
     * 顺序按表名排序，保证指纹只跟数据内容有关、不受配置书写顺序影响。
     */
    private List<String> existingTables(List<String> wanted) {
        if (wanted.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(", ", java.util.Collections.nCopies(wanted.size(), "?"));
        String sql = "SELECT table_name FROM information_schema.tables"
                + " WHERE table_schema = ? AND table_name IN (" + placeholders + ")"
                + " ORDER BY table_name";
        List<String> found = jdbcTemplate.queryForList(sql, String.class,
                concatFirst(database, wanted));
        List<String> missing = new ArrayList<>(wanted);
        missing.removeAll(found);
        if (!missing.isEmpty()) {
            log.warn("自动备份：配置里这些表在库中不存在，已跳过：{}", missing);
        }
        return found;
    }

    private Object[] concatFirst(String first, List<String> rest) {
        Object[] args = new Object[rest.size() + 1];
        args[0] = first;
        for (int i = 0; i < rest.size(); i++) {
            args[i + 1] = rest.get(i);
        }
        return args;
    }

    private List<String> tableList() {
        List<String> list = new ArrayList<>();
        for (String part : tables.split(",")) {
            String name = part.trim();
            if (name.isEmpty()) {
                continue;
            }
            if (!TABLE_NAME.matcher(name).matches()) {
                log.warn("自动备份：表名配置不合法，已忽略：{}", name);
                continue;
            }
            list.add(name);
        }
        return list;
    }

    private String readFingerprint(Path base) {
        Path file = base.resolve(FP_FILE);
        if (!Files.exists(file)) {
            return null;
        }
        try {
            List<String> lines = Files.readAllLines(file, StandardCharsets.UTF_8);
            return lines.isEmpty() ? null : lines.get(0).trim();
        } catch (IOException e) {
            log.warn("自动备份：读取指纹文件失败，按无指纹处理", e);
            return null;
        }
    }

    private void writeFingerprint(Path base, String fingerprint) {
        if (fingerprint == null) {
            return;
        }
        Path file = base.resolve(FP_FILE);
        String content = fingerprint + "\n"
                + "上次留档: " + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) + "\n";
        try {
            Files.writeString(file, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            // 指纹没写成功只会让下次多备份一份，不影响数据安全，记日志即可
            log.warn("自动备份：指纹文件写入失败，下次检查会重复留档", e);
        }
    }

    private long countBackups(Path base) {
        try (Stream<Path> files = Files.list(base)) {
            return files.filter(this::isBackupFile).count();
        } catch (IOException e) {
            return 0;
        }
    }

    /** 只留最近 keep 份，按文件名（含 yyyyMMdd_HHmmss）从旧到新，超出的删掉 */
    private void prune(Path base) {
        if (keep <= 0) {
            log.warn("自动备份：keep={}，不做滚动清理", keep);
            return;
        }
        try (Stream<Path> files = Files.list(base)) {
            List<Path> backups = files
                    .filter(this::isBackupFile)
                    .sorted(Comparator.comparing(p -> p.getFileName().toString()))
                    .toList();
            int excess = backups.size() - keep;
            for (int i = 0; i < excess; i++) {
                Path old = backups.get(i);
                try {
                    Files.deleteIfExists(old);
                    log.info("自动备份：超出保留份数，删除旧备份 {}", old.getFileName());
                } catch (IOException e) {
                    log.warn("自动备份：删除旧备份失败 {}", old.getFileName(), e);
                }
            }
        } catch (IOException e) {
            log.warn("自动备份：清理旧备份失败", e);
        }
    }

    private boolean isBackupFile(Path p) {
        String name = p.getFileName().toString();
        return name.startsWith(PREFIX) && name.endsWith(SUFFIX);
    }

    private String shortFingerprint(String fp) {
        return fp.substring(0, 8);
    }

    private String md5(String raw) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("计算指纹失败", e);
        }
    }
}
