package com.giftledger.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.common.PasswordGenerator;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 首次启动无用户时，初始化管理员账号。
 *
 * 初始密码不再写死成 admin123：每次部署现生成一个 16 位随机口令，只在这条日志里出现一次，
 * 并且标成「首次登录必须先改密码」，不让一个全互联网都知道的口令挂着。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        Long count = sysUserMapper.selectCount(new LambdaQueryWrapper<>());
        if (count != null && count > 0) {
            return;
        }
        String plain = PasswordGenerator.random();
        SysUser admin = new SysUser();
        admin.setUsername("admin");
        admin.setPasswordHash(passwordEncoder.encode(plain));
        admin.setRealName("管理员");
        admin.setRole("admin");
        // 初始口令只在这一条日志里出现一次，登录后不改密码不能做别的事
        admin.setMustChangePwd(1);
        sysUserMapper.insert(admin);
        log.warn("");
        log.warn("================ 首次部署，已创建管理员账号 ================");
        log.warn("  账号：admin");
        log.warn("  初始密码：{}", plain);
        log.warn("  这串密码只在这里显示一次，请立刻记下（docker compose logs backend | grep 初始密码）");
        log.warn("  首次登录必须先改成自己的密码，改之前只能打开改密码这一个页面");
        log.warn("=========================================================");
        log.warn("");
    }
}
