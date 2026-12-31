package com.giftledger.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;

/**
 * 统一的时间源：登录限速要按“现在几点”判断窗口与解锁时间，
 * 注入 Clock 而不是到处 System.currentTimeMillis()，单测里才能把时间拨来拨去。
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemDefaultZone();
    }
}
