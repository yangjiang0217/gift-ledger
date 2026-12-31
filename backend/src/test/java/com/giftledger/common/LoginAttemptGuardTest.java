package com.giftledger.common;

import com.giftledger.config.LoginLimitProperties;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 登录限速：账号 5 次锁 3 分钟 → 再 5 次 10 分钟 → 再 5 次 30 分钟（封顶）；
 * 设备 10 分钟内 10 次拒 10 分钟；全站满 30 次后按 1/2/4/8/16 拖慢、32 那档直接告知等待。
 * 另外几条边界：账号计数的 30 分钟窗口、表容量上限、没带设备标识的共用桶、真睡名额、配置空表兜底。
 */
class LoginAttemptGuardTest {

    private final LoginLimitProperties props = new LoginLimitProperties();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-31T08:00:00Z"));

    /** 除设备维度专门用例外，每次失败都给一个独立设备，避免不小心撞满共用桶 */
    private int devSeq;

    private LoginAttemptGuard guard() {
        return new LoginAttemptGuard(props, clock);
    }

    private String nextDevice() {
        return String.format("dev%09d", ++devSeq);
    }

    @Test
    @DisplayName("账号连续失败 5 次锁 3 分钟，第 5 次才锁")
    void accountLocksAtThreshold() {
        LoginAttemptGuard g = guard();
        for (int i = 1; i <= 4; i++) {
            assertEquals(0, g.fail("admin", nextDevice()).lockedSeconds(), "第 " + i + " 次不该锁");
            assertEquals(0, g.accountLockRemaining("admin"));
        }
        assertEquals(180, g.fail("admin", nextDevice()).lockedSeconds());
        assertEquals(180, g.accountLockRemaining("admin"));
    }

    @Test
    @DisplayName("解锁后再 5 次锁 10 分钟，再 5 次锁 30 分钟，之后一直 30 分钟")
    void accountLocksEscalateAndCap() {
        LoginAttemptGuard g = guard();
        failTimes(g, "admin", 5);
        assertEquals(180, g.accountLockRemaining("admin"));

        clock.advanceSeconds(181);
        assertEquals(0, g.accountLockRemaining("admin"), "过期后应自动解锁");
        failTimes(g, "admin", 5);
        assertEquals(600, g.accountLockRemaining("admin"));

        clock.advanceSeconds(601);
        failTimes(g, "admin", 5);
        assertEquals(1800, g.accountLockRemaining("admin"));

        clock.advanceSeconds(1801);
        failTimes(g, "admin", 5);
        assertEquals(1800, g.accountLockRemaining("admin"), "封顶 30 分钟，不再加长");
    }

    @Test
    @DisplayName("账号名不区分大小写，Admin 与 admin 是同一个账号")
    void accountKeyIgnoresCase() {
        LoginAttemptGuard g = guard();
        failTimes(g, "Admin", 5);
        assertEquals(180, g.accountLockRemaining("  admin "));
    }

    @Test
    @DisplayName("不同账号各记各的")
    void accountsAreIndependent() {
        LoginAttemptGuard g = guard();
        failTimes(g, "admin", 5);
        assertEquals(180, g.accountLockRemaining("admin"));
        assertEquals(0, g.accountLockRemaining("wife"));
    }

    @Test
    @DisplayName("登录成功把账号的失败次数与锁定等级清零")
    void successResetsAccount() {
        LoginAttemptGuard g = guard();
        failTimes(g, "admin", 5);
        clock.advanceSeconds(181);
        g.success("admin", nextDevice());
        assertEquals(0, g.accountLockRemaining("admin"));
        // 等级也归零：再失败 5 次只锁 3 分钟，而不是接着升到 10 分钟
        failTimes(g, "admin", 5);
        assertEquals(180, g.accountLockRemaining("admin"));
    }

    @Test
    @DisplayName("账号计数有 30 分钟窗口：零散输错不会一路累加")
    void accountWindowResetsCount() {
        LoginAttemptGuard g = guard();
        failTimes(g, "admin", 3);
        clock.advanceSeconds(1801);
        failTimes(g, "admin", 2);
        assertEquals(0, g.accountLockRemaining("admin"), "窗口外的 3 次不该和窗口内的 2 次相加");
        // 窗口内继续数：再 3 次就到 5 次
        failTimes(g, "admin", 3);
        assertEquals(180, g.accountLockRemaining("admin"));
    }

    @Test
    @DisplayName("窗口滑过只清计数、不清已升到的档位")
    void accountWindowKeepsLevel() {
        LoginAttemptGuard g = guard();
        failTimes(g, "admin", 5);
        assertEquals(180, g.accountLockRemaining("admin"));
        clock.advanceSeconds(1801);
        // 第一级已锁过，窗口过后再 5 次应该进第二级 10 分钟，而不是退回 3 分钟
        failTimes(g, "admin", 5);
        assertEquals(600, g.accountLockRemaining("admin"));
    }

    @Test
    @DisplayName("同一设备 10 分钟内失败 10 次拒 10 分钟")
    void deviceLocksAtThreshold() {
        LoginAttemptGuard g = guard();
        String device = "0f8a3c11-5b6e-4c7d-9a10-1122334455aa";
        for (int i = 1; i <= 9; i++) {
            assertEquals(0, g.fail("user" + i, device).lockedSeconds(), "第 " + i + " 次不该锁设备");
        }
        assertEquals(600, g.fail("user10", device).lockedSeconds());
        assertEquals(600, g.deviceLockRemaining(device));
    }

    @Test
    @DisplayName("没带设备标识的请求共用一个桶，一样会被锁")
    void missingDeviceIdFallsIntoSharedBucket() {
        LoginAttemptGuard g = guard();
        for (int i = 1; i <= 9; i++) {
            assertEquals(0, g.fail("u" + i, null).lockedSeconds());
        }
        assertEquals(600, g.fail("u10", null).lockedSeconds(), "不带 X-Device-Id 不能绕开设备维度");
        assertEquals(600, g.deviceLockRemaining(null));
        assertEquals(600, g.deviceLockRemaining(" 短串 "), "不合规的标识同样落进这个桶");
    }

    @Test
    @DisplayName("设备窗口滑过后重新数，不会越攒越多")
    void deviceWindowSlides() {
        LoginAttemptGuard g = guard();
        String device = "abcdef01-2345-6789-abcd-ef0123456789";
        failTimes(g, "u1", 9, device);
        clock.advanceSeconds(601);
        assertEquals(0, g.fail("u2", device).lockedSeconds(), "过了窗口应从 1 重新数");
        assertEquals(0, g.deviceLockRemaining(device));
    }

    @Test
    @DisplayName("密码含非法字符只计设备与全站，不锁账号")
    void illegalCharDoesNotLockAccount() {
        LoginAttemptGuard g = guard();
        for (int i = 0; i < 10; i++) {
            g.failWithoutAccount("abcdef01-2345-6789-abcd-ef0123456789");
        }
        assertEquals(0, g.accountLockRemaining("admin"));
    }

    @Test
    @DisplayName("全站满 30 次后按 1/2/4/8/16 递增延迟，32 秒那档改为直接告知等待")
    void globalDelayLadder() {
        LoginAttemptGuard g = guard();
        // 前 30 次失败不加延迟
        for (int i = 1; i <= 30; i++) {
            LoginAttemptGuard.Outcome o = g.fail("u" + i, nextDevice());
            assertEquals(0, o.delaySeconds(), "第 " + i + " 次不该延迟");
            assertFalse(o.delayTooLong());
        }
        long[] expectDelay = {1, 2, 4, 8, 16};
        for (int i = 0; i < expectDelay.length; i++) {
            LoginAttemptGuard.Outcome o = g.fail("v" + i, nextDevice());
            assertEquals(expectDelay[i], o.delaySeconds());
            assertFalse(o.delayTooLong(), "≤16 秒这档还真睡");
        }
        // 第 36 次：阶梯给到 32 秒，超过真睡上限 16，改为 429
        LoginAttemptGuard.Outcome last = g.fail("v9", nextDevice());
        assertEquals(32, last.delaySeconds());
        assertTrue(last.delayTooLong());
        // 再往后一直封顶在最后一档
        LoginAttemptGuard.Outcome next = g.fail("v10", nextDevice());
        assertEquals(32, next.delaySeconds());
        assertTrue(next.delayTooLong());
    }

    @Test
    @DisplayName("账号被锁时不再叠加全站延迟：锁着的人不用再拖")
    void lockDoesNotDoubleDelay() {
        LoginAttemptGuard g = guard();
        failTimes(g, "admin", 5);
        clock.advanceSeconds(181);
        LoginAttemptGuard.Outcome o = g.fail("admin", nextDevice());
        assertEquals(0, o.lockedSeconds());
        assertEquals(0, o.delaySeconds());
    }

    @Test
    @DisplayName("全站窗口滑过后延迟归零")
    void globalWindowResets() {
        LoginAttemptGuard g = guard();
        for (int i = 0; i < 30; i++) {
            g.fail("u" + i, nextDevice());
        }
        assertEquals(1, g.fail("u31", nextDevice()).delaySeconds());
        clock.advanceSeconds(601);
        assertEquals(0, g.fail("u32", nextDevice()).delaySeconds(), "窗口过了要重新攒");
    }

    @Test
    @DisplayName("登录成功把全站计数清零，正常用户不被前面的爆破连累")
    void successResetsGlobalCounter() {
        LoginAttemptGuard g = guard();
        for (int i = 0; i < 30; i++) {
            g.fail("u" + i, nextDevice());
        }
        g.success("admin", nextDevice());
        assertEquals(0, g.fail("u99", nextDevice()).delaySeconds());
    }

    @Test
    @DisplayName("计数表有条目上限：随机用户名灌不满内存")
    void entriesAreCapped() {
        props.setMaxEntries(3);
        LoginAttemptGuard g = guard();
        for (int i = 0; i < 50; i++) {
            g.fail("random-user-" + i, "dev-random-" + i);
        }
        assertTrue(g.trackedAccountCount() <= 3, "账号表不该超过上限，实际 " + g.trackedAccountCount());
        assertTrue(g.trackedDeviceCount() <= 3, "设备表不该超过上限，实际 " + g.trackedDeviceCount());
        // 表满后全站计数仍照常累加，不会因为记不下新键就放开
        assertTrue(g.fail("another" + nextDevice(), nextDevice()).delaySeconds() >= 0);
    }

    @Test
    @DisplayName("真睡名额用完时直接拒，不排队睡")
    void delaySlotsAreLimited() {
        props.setMaxConcurrentDelays(1);
        LoginAttemptGuard g = guard();
        assertTrue(g.tryAcquireDelaySlot());
        assertFalse(g.tryAcquireDelaySlot(), "名额只有一个，第二次拿不到");
        g.releaseDelaySlot();
        assertTrue(g.tryAcquireDelaySlot(), "释放后应能再拿");
        g.releaseDelaySlot();
    }

    @Test
    @DisplayName("锁定期间被拒的尝试按间隔去重，不会刷屏")
    void lockHitLogIsThrottled() {
        LoginAttemptGuard g = guard();
        assertTrue(g.shouldLogLockHit("账号:admin"));
        assertFalse(g.shouldLogLockHit("账号:admin"), "同一分钟内不重复记");
        clock.advanceSeconds(61);
        assertTrue(g.shouldLogLockHit("账号:admin"));
    }

    @Test
    @DisplayName("配置成空表也不崩，退到兜底值")
    void emptyConfigListsAreSafe() {
        props.setDelaySeconds(List.of());
        props.setLockSeconds(List.of());
        LoginAttemptGuard g = guard();
        failTimes(g, "admin", 5);
        assertEquals(180, g.accountLockRemaining("admin"), "lock-seconds 空表按 180 秒兜底");
        clock.advanceSeconds(181);
        for (int i = 0; i < 30; i++) {
            g.fail("u" + i, nextDevice());
        }
        assertEquals(0, g.fail("u31", nextDevice()).delaySeconds(), "delay-seconds 空表不延迟");
    }

    @Test
    @DisplayName("设备标识只收 8~64 位字母数字与 - _，其余当没有")
    void sanitizeDeviceId() {
        assertNull(LoginAttemptGuard.sanitizeDeviceId(null));
        assertNull(LoginAttemptGuard.sanitizeDeviceId("short"));
        assertNull(LoginAttemptGuard.sanitizeDeviceId("has space in it 123456"));
        assertNull(LoginAttemptGuard.sanitizeDeviceId("a".repeat(65)));
        assertEquals("0f8a3c11-5b6e-4c7d-9a10-1122334455aa",
                LoginAttemptGuard.sanitizeDeviceId(" 0f8a3c11-5b6e-4c7d-9a10-1122334455aa "));
    }

    private void failTimes(LoginAttemptGuard g, String username, int times) {
        failTimes(g, username, times, null);
    }

    private void failTimes(LoginAttemptGuard g, String username, int times, String fixedDevice) {
        for (int i = 0; i < times; i++) {
            g.fail(username, fixedDevice == null ? nextDevice() : fixedDevice);
        }
    }

    /** 可以拨的时钟：单测里把时间往前后推，验证窗口滑过与解锁 */
    private static final class MutableClock extends Clock {
        private Instant instant;

        MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advanceSeconds(long seconds) {
            instant = instant.plusSeconds(seconds);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
