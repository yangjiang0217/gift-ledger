package com.giftledger.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;

import javax.sql.DataSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 自动备份的关键行为：数据没变不留档、变了才留档、超出份数滚动删旧的。
 */
class AutoBackupServiceTest {

    @TempDir
    Path dir;

    private BackupService backupService;
    private AutoBackupService service;

    @BeforeEach
    void setUp() {
        backupService = Mockito.mock(BackupService.class);
        DataSource dataSource = Mockito.mock(DataSource.class);
        service = Mockito.spy(new AutoBackupService(dataSource, backupService));
        ReflectionTestUtils.setField(service, "enabled", true);
        ReflectionTestUtils.setField(service, "dir", dir.toString());
        ReflectionTestUtils.setField(service, "keep", 30);
        ReflectionTestUtils.setField(service, "tables", "gift_record,contact,sys_user");
        // 备份动作成功即写出一个假文件，不需要真 mysqldump
        doAnswer(inv -> {
            Path dest = inv.getArgument(0);
            Files.writeString(dest, "fake-zip", StandardCharsets.UTF_8);
            return null;
        }).when(backupService).writeBackupToFile(any(Path.class));
    }

    @Test
    void 数据没变时不产生新备份() throws IOException {
        seedBackups(3);
        writeFingerprint("fp-unchanged");
        Mockito.doReturn("fp-unchanged").when(service).fingerprint();

        assertFalse(service.runIfChanged());
        verify(backupService, never()).writeBackupToFile(any(Path.class));
        assertEquals(3, countZip());
    }

    @Test
    void 数据变了才留档并更新指纹() throws IOException {
        seedBackups(2);
        writeFingerprint("fp-old");
        Mockito.doReturn("fp-new").when(service).fingerprint();

        assertTrue(service.runIfChanged());
        verify(backupService).writeBackupToFile(any(Path.class));
        assertEquals(3, countZip());
        assertTrue(Files.readString(dir.resolve(".fingerprint")).startsWith("fp-new"));
    }

    @Test
    void 历史备份被清空后即使指纹相同也重新留档() throws IOException {
        writeFingerprint("fp-same");
        Mockito.doReturn("fp-same").when(service).fingerprint();

        assertTrue(service.runIfChanged());
        assertEquals(1, countZip());
    }

    @Test
    void 超出保留份数时删最旧的() throws IOException {
        seedBackups(30);
        writeFingerprint("fp-old");
        ReflectionTestUtils.setField(service, "keep", 30);
        Mockito.doReturn("fp-new").when(service).fingerprint();

        assertTrue(service.runIfChanged());

        assertEquals(30, countZip());
        List<String> names = zipNames();
        assertEquals("auto_20260101_0101.zip", names.get(0), "最旧的那份应被删掉");
        assertTrue(names.contains("auto_20260101_0102.zip"), "第 2 旧的应保留");
    }

    @Test
    void 关闭开关时不检查也不留档() throws IOException {
        ReflectionTestUtils.setField(service, "enabled", false);
        seedBackups(1);
        Mockito.doReturn("fp-new").when(service).fingerprint();

        service.scheduled();
        verify(backupService, never()).writeBackupToFile(any(Path.class));
        assertEquals(1, countZip());
    }

    /** 造 n 份历史备份，文件名按 auto_20260101_0100 + i 递增，保证可按名字排序 */
    private void seedBackups(int n) throws IOException {
        for (int i = 0; i < n; i++) {
            String name = String.format("auto_20260101_%04d.zip", 100 + i);
            Files.writeString(dir.resolve(name), "old", StandardCharsets.UTF_8);
        }
    }

    private void writeFingerprint(String fp) throws IOException {
        Files.writeString(dir.resolve(".fingerprint"), fp + "\n上次留档: 2026-01-01 03:00:00\n", StandardCharsets.UTF_8);
    }

    private long countZip() throws IOException {
        return zipNames().size();
    }

    private List<String> zipNames() throws IOException {
        try (Stream<Path> files = Files.list(dir)) {
            return files.map(p -> p.getFileName().toString())
                    .filter(n -> n.startsWith("auto_") && n.endsWith(".zip"))
                    .sorted()
                    .toList();
        }
    }
}
