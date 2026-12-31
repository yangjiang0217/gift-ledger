package com.giftledger.common;

import com.giftledger.config.LoginLimitProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Semaphore;

/**
 * 登录失败限速：账号锁定 + 设备锁定 + 全站递增延迟。
 *
 * 三个维度都不依赖来源 IP：家用 NAT、反代、隧道、运营商基站都会让 IP 变成一大群人的共同地址，
 * 而 X-Forwarded-For 客户端还能伪造；IP 只留在操作日志里给人自查，不参与判定。
 *
 * 计数放内存：单容器、且限速是短期防护，重启清零可以接受，长期痕迹本来就在 op_log 里。
 * 但内存有三处必须设边界，否则限速本身会变成攻击面：
 * 1. 三张表的条目数有上限，免得有人拿随机用户名、随机设备串把内存灌满；
 * 2. 同时真睡的请求数有上限，免得被并发失败拖满 Tomcat 线程池；
 * 3. 账号失败计数带时间窗口，零散输错不会一路累加。
 */
@Slf4j
@Component
public class LoginAttemptGuard {

    /** 没带设备标识的请求共用一个桶：脚本天然不带这个头，不能因此整个设备维度失效 */
    static final String NO_DEVICE_KEY = "no-device-id";

    private final LoginLimitProperties props;
    private final Clock clock;

    /** 账号 → 连续失败与锁定状态 */
    private final Map<String, Entry> accounts = new ConcurrentHashMap<>();

    /** 设备标识（前端 localStorage 里的随机 UUID）→ 窗口内失败次数与锁定状态 */
    private final Map<String, Entry> devices = new ConcurrentHashMap<>();

    /** 全站维度的失败计数：没有键，天然不受代理与伪造影响 */
    private final GlobalCounter global = new GlobalCounter();

    /** 锁定期间被拒的尝试，同一对象最多每隔多少秒记一次日志 */
    private final Map<String, Long> lockHitLoggedAt = new ConcurrentHashMap<>();

    /** 同时真睡的请求数，超出的直接拒，避免线程池被睡满 */
    private final Semaphore delaySlots;

    private volatile long lastSweepAt;

    public LoginAttemptGuard(LoginLimitProperties props, Clock clock) {
        this.props = props;
        this.clock = clock;
        this.delaySlots = new Semaphore(Math.max(1, props.getMaxConcurrentDelays()));
    }

    /** 结果：要么放行，要么锁定，要么延迟后再拒 */
    public record Outcome(long lockedSeconds, long delaySeconds, boolean delayTooLong) {
        static final Outcome OK = new Outcome(0, 0, false);

        /** 这次是否锁住了 */
        public boolean locked() {
            return lockedSeconds > 0;
        }
    }

    /** 账号还剩多少秒解锁，0 表示没锁 */
    public long accountLockRemaining(String username) {
        if (username == null || username.isBlank()) {
            return 0;
        }
        Entry e = accounts.get(keyOf(username));
        return e == null ? 0 : remaining(e.lockedUntil);
    }

    /** 设备还剩多少秒解锁，0 表示没锁；没带标识的按共用的兜底桶算 */
    public long deviceLockRemaining(String deviceId) {
        Entry e = devices.get(deviceKey(deviceId));
        return e == null ? 0 : remaining(e.lockedUntil);
    }

    /**
     * 记一次登录失败（密码不对这类），返回这次要不要锁定或延迟。
     *
     * @param username 账号名，可为空（空则只计设备与全站）
     * @param deviceId 设备标识，可为空（空则计入共用的兜底桶）
     */
    public Outcome fail(String username, String deviceId) {
        long now = clock.millis();
        sweepIfDue(now);

        // 设备维度先算：同一台设备挨个账号试，账号维度盯不住
        long deviceLock = countDevice(deviceKey(deviceId), now);
        // 账号维度
        long accountLock = 0;
        if (username != null && !username.isBlank()) {
            accountLock = countAccount(keyOf(username), now);
        }
        // 全站延迟：只有没被锁才需要拖慢
        long delay = 0;
        boolean tooLong = false;
        if (deviceLock == 0 && accountLock == 0) {
            int fails = global.incrementInWindow(now, props.getGlobalWindowSeconds() * 1000L);
            delay = delayFor(fails);
            if (delay > props.getMaxSleepSeconds()) {
                tooLong = true;
            }
        }
        return new Outcome(Math.max(deviceLock, accountLock), delay, tooLong);
    }

    /** 只计设备与全站（如密码含非法字符，不是猜密码，不该把账号锁掉） */
    public Outcome failWithoutAccount(String deviceId) {
        return fail(null, deviceId);
    }

    /** 登录成功：账号与设备计数清零，全站计数也归零（能成功说明不是纯爆破） */
    public void success(String username, String deviceId) {
        if (username != null && !username.isBlank()) {
            accounts.remove(keyOf(username));
        }
        devices.remove(deviceKey(deviceId));
        global.reset();
    }

    /**
     * 占一个真睡名额：拿不到说明现在睡着的请求已经到上限，调用方应直接回 429 而不是排队睡。
     * 这样即使被大规模并发打，线程也不会被睡满。
     */
    public boolean tryAcquireDelaySlot() {
        return delaySlots.tryAcquire();
    }

    public void releaseDelaySlot() {
        delaySlots.release();
    }

    /** 锁定期间被拒的尝试要不要记日志：同一对象每分钟最多一条，别被刷屏 */
    public boolean shouldLogLockHit(String key) {
        long now = clock.millis();
        long interval = Math.max(1, props.getLockHitLogSeconds()) * 1000L;
        boolean[] record = new boolean[1];
        lockHitLoggedAt.compute(key, (k, prev) -> {
            if (prev != null && now - prev < interval) {
                return prev;
            }
            record[0] = true;
            return now;
        });
        return record[0];
    }

    /** 当前记录的账号条目数（监控与单测用） */
    public int trackedAccountCount() {
        return accounts.size();
    }

    /** 当前记录的设备条目数（监控与单测用） */
    public int trackedDeviceCount() {
        return devices.size();
    }

    /** 延迟阶梯：失败次数超出阈值后逐级加长，封顶最后一档；配置成空表时不延迟 */
    private long delayFor(int fails) {
        int over = fails - props.getGlobalFailThreshold();
        if (over <= 0) {
            return 0;
        }
        List<Integer> steps = props.getDelaySeconds();
        if (steps == null || steps.isEmpty()) {
            return 0;
        }
        int idx = Math.min(over - 1, steps.size() - 1);
        return steps.get(idx);
    }

    /** 账号计数：窗口内满阈值就升一级锁定，解锁后同一窗口内继续数 */
    private long countAccount(String key, long now) {
        if (!ensureCapacity(accounts, key, now)) {
            return 0;
        }
        long[] lock = new long[1];
        long windowMs = props.getAccountWindowSeconds() * 1000L;
        accounts.compute(key, (k, cur) -> {
            Entry v = cur == null ? new Entry(now) : cur;
            v.touch(now);
            // 窗口外没有新的失败：计数归零，但已升到的锁定档位保留（免得等一会儿就能重新从 3 分钟开始试）
            if (now - v.windowStart > windowMs) {
                v.windowStart = now;
                v.fails = 0;
            }
            v.fails++;
            if (v.fails >= props.getAccountThreshold()) {
                v.level++;
                v.lockedUntil = now + lockSecondsFor(v.level) * 1000L;
                // 锁上之后连续失败重新从 0 数，解锁后要再攒 5 次才升下一级
                v.fails = 0;
                v.windowStart = now;
                lock[0] = lockSecondsFor(v.level);
            }
            return v;
        });
        return lock[0];
    }

    /** 设备计数：窗口内满阈值就拒一段时间，窗口滑过重新数 */
    private long countDevice(String key, long now) {
        if (!ensureCapacity(devices, key, now)) {
            return 0;
        }
        long[] lock = new long[1];
        long windowMs = props.getDeviceWindowSeconds() * 1000L;
        devices.compute(key, (k, cur) -> {
            Entry v = cur == null ? new Entry(now) : cur;
            v.touch(now);
            if (now - v.windowStart > windowMs) {
                v.windowStart = now;
                v.fails = 0;
            }
            v.fails++;
            if (v.fails >= props.getDeviceThreshold()) {
                int seconds = Math.max(1, props.getDeviceLockSeconds());
                v.lockedUntil = now + seconds * 1000L;
                v.fails = 0;
                v.windowStart = now;
                lock[0] = seconds;
            }
            return v;
        });
        return lock[0];
    }

    /** 第 level 级锁定多少秒；配置表被清空时退到 180 秒兜底，不让首次触发就抛异常 */
    private int lockSecondsFor(int level) {
        List<Integer> locks = props.getLockSeconds();
        if (locks == null || locks.isEmpty()) {
            log.warn("app.login-limit.lock-seconds 配置为空，按 180 秒兜底");
            return 180;
        }
        int idx = Math.min(level - 1, locks.size() - 1);
        return Math.max(1, locks.get(idx));
    }

    private long remaining(long until) {
        long left = until - clock.millis();
        return left <= 0 ? 0 : (left + 999) / 1000;
    }

    /**
     * 表满了就不再记新键：先强制清一遍过期项，还满就放弃这次计数（全站维度仍照常累加）。
     * 宁可少记一个陌生账号，也不能让内存被随机用户名顶爆。
     */
    private boolean ensureCapacity(Map<String, Entry> map, String key, long now) {
        int max = Math.max(1, props.getMaxEntries());
        if (map.size() < max || map.containsKey(key)) {
            return true;
        }
        sweepAll(now);
        if (map.size() < max) {
            return true;
        }
        log.warn("登录限速计数表已满（{} 条），本次不再记录新键", map.size());
        return false;
    }

    /** 顺手清理过期条目：最多 5 分钟一次，避免长期占内存 */
    private void sweepIfDue(long now) {
        if (now - lastSweepAt < props.getSweepSeconds() * 1000L) {
            return;
        }
        lastSweepAt = now;
        sweepAll(now);
    }

    private void sweepAll(long now) {
        // 清理窗口要盖住最长的那个统计窗口，否则账号的 30 分钟窗口还没用完，档位就被清掉了
        long idleMs = Math.max(Math.max(props.getDeviceWindowSeconds(), props.getGlobalWindowSeconds()),
                props.getAccountWindowSeconds()) * 1000L
                + Math.max(1, lockSecondsFor(1)) * 1000L;
        accounts.entrySet().removeIf(e -> now - e.getValue().lastTouched > idleMs && e.getValue().lockedUntil <= now);
        devices.entrySet().removeIf(e -> now - e.getValue().lastTouched > idleMs && e.getValue().lockedUntil <= now);
        long logIdle = Math.max(1, props.getLockHitLogSeconds()) * 1000L * 10;
        lockHitLoggedAt.entrySet().removeIf(e -> now - e.getValue() > logIdle);
    }

    /** 账号名不区分大小写：Admin 与 admin 是同一个账号 */
    private String keyOf(String raw) {
        return raw.trim().toLowerCase();
    }

    /** 设备键：没带标识的落进共用桶，避免「只要不带这个头，设备维度就不存在」 */
    private String deviceKey(String deviceId) {
        String cleaned = sanitizeDeviceId(deviceId);
        return cleaned == null ? NO_DEVICE_KEY : cleaned;
    }

    /**
     * 设备标识做形状校验：只收 8~64 位的字母数字与 - _，其余一律当没有。
     * 放在这里的用意是让计数键可控，别让请求头随便塞一长串把内存顶爆。
     */
    public static String sanitizeDeviceId(String raw) {
        if (raw == null) {
            return null;
        }
        String v = raw.trim();
        if (v.length() < 8 || v.length() > 64) {
            return null;
        }
        for (int i = 0; i < v.length(); i++) {
            char c = v.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_';
            if (!ok) {
                return null;
            }
        }
        return v;
    }

    static final class Entry {
        int fails;
        int level;
        long lockedUntil;
        long lastTouched;
        long windowStart;

        Entry(long now) {
            this.lastTouched = now;
            this.windowStart = now;
        }

        void touch(long now) {
            this.lastTouched = now;
        }
    }

    /** 全站计数：取窗口起点与累加合成一次加锁，并发下不会把同一次失败算丢 */
    static final class GlobalCounter {
        private long windowStart;
        private int fails;

        synchronized int incrementInWindow(long now, long windowMs) {
            if (windowStart == 0 || now - windowStart > windowMs) {
                windowStart = now;
                fails = 0;
            }
            return ++fails;
        }

        synchronized void reset() {
            fails = 0;
            windowStart = 0;
        }
    }
}
