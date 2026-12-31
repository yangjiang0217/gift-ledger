package com.giftledger.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 登录失败限速的参数，默认值就是线上口径；要临时放宽/收紧就改 application.yml 或环境变量。
 *
 * 三层，一层都不依赖 IP：
 * 1. 账号锁定：连续失败 5 次锁 3 分钟，再 5 次锁 10 分钟，再 5 次锁 30 分钟（封顶）；
 * 2. 设备维度：同一台设备 10 分钟内失败 10 次，拒 10 分钟（用于同一出口 IP 下区分设备）；
 * 3. 全站速率：10 分钟内全站失败满 30 次后，每次失败递增延迟 1/2/4/8/16/32 秒。
 *
 * 第 3 层超过 max-sleep-seconds 的那一级不再真睡，而是直接返回 429 并告知等待时间：
 * 前端登录请求超时只有 30 秒，真睡 32 秒会先被前端判成“网络异常”，
 * 而且长时间占用 Tomcat 线程被并发失败拖满也不好。
 * 另外真睡的并发数另有 max-concurrent-delays 兜底，超出的直接 429。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.login-limit")
public class LoginLimitProperties {

    /** 账号连续失败多少次触发锁定 */
    private int accountThreshold = 5;

    /** 账号失败计数的有效窗口（秒）：窗口内没有新的失败，计数归零，已升到的锁定档位保留 */
    private int accountWindowSeconds = 1800;

    /** 账号逐级锁定时长（秒）：第 1 次 3 分钟，第 2 次 10 分钟，第 3 次起 30 分钟 */
    private List<Integer> lockSeconds = new ArrayList<>(List.of(180, 600, 1800));

    /** 设备维度：统计窗口（秒） */
    private int deviceWindowSeconds = 600;

    /** 设备维度：同一设备窗口内失败多少次锁定 */
    private int deviceThreshold = 10;

    /** 设备维度：锁定时长（秒） */
    private int deviceLockSeconds = 600;

    /** 全站维度的统计窗口（秒） */
    private int globalWindowSeconds = 600;

    /** 全站窗口内失败满多少次开始加延迟 */
    private int globalFailThreshold = 30;

    /** 递增延迟阶梯（秒） */
    private List<Integer> delaySeconds = new ArrayList<>(List.of(1, 2, 4, 8, 16, 32));

    /** 超过这一级的延迟不再真睡，改为直接返回 429；要与前端登录超时（30 秒）拉开余量 */
    private int maxSleepSeconds = 16;

    /** 清理过期计数的间隔（秒），顺手在请求里做，不额外开调度线程 */
    private int sweepSeconds = 300;

    /** 账号表、设备表各自的条目上限：防止有人用随机用户名/随机设备串把内存灌满 */
    private int maxEntries = 20000;

    /** 同时真睡的请求数上限：超出的直接 429，避免被并发失败拖满 Tomcat 线程池 */
    private int maxConcurrentDelays = 20;

    /** 锁定期间被拒的尝试，同一对象最多每隔多少秒记一条日志 */
    private int lockHitLogSeconds = 60;
}
