package com.giftledger.config;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/**
 * 首次启动无用户时，初始化默认管理员账号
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
        SysUser admin = new SysUser();
        admin.setUsername("admin");
        admin.setPasswordHash(passwordEncoder.encode("admin123"));
        admin.setRealName("管理员");
        admin.setRole("admin");
        sysUserMapper.insert(admin);
        log.info("已创建默认管理员账号 admin，初始密码 admin123，请登录后尽快修改");
    }
}
