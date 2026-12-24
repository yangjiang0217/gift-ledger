package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.common.BizException;
import com.giftledger.dto.ChangePasswordRequest;
import com.giftledger.dto.ProfileUpdateRequest;
import com.giftledger.dto.UserSaveRequest;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.SysUserMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.PermissionGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class SysUserService {

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;

    /** 随机密码用的字符集：去掉 0O1lI 这类容易看错的 */
    private static final String PWD_CHARS = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int RESET_PWD_LENGTH = 12;

    public List<SysUser> list() {
        PermissionGuard.requireAdmin();
        List<SysUser> users = sysUserMapper.selectList(
                new LambdaQueryWrapper<SysUser>().orderByAsc(SysUser::getId));
        users.forEach(u -> u.setPasswordHash(null));
        return users;
    }

    public void create(UserSaveRequest req) {
        PermissionGuard.requireAdmin();
        if (!StringUtils.hasText(req.getPassword()) || req.getPassword().length() < 6) {
            throw new BizException("密码不能为空且至少 6 位");
        }
        Long exists = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, req.getUsername().trim()));
        if (exists != null && exists > 0) {
            throw new BizException("账号已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(req.getUsername().trim());
        user.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        user.setRealName(req.getRealName());
        user.setRole(req.getRole());
        sysUserMapper.insert(user);
    }

    public void update(UserSaveRequest req) {
        PermissionGuard.requireAdmin();
        if (req.getId() == null) {
            throw new BizException("缺少用户ID");
        }
        SysUser exist = sysUserMapper.selectById(req.getId());
        if (exist == null) {
            throw new BizException("用户不存在");
        }
        exist.setRealName(req.getRealName());
        exist.setRole(req.getRole());
        if (StringUtils.hasText(req.getPassword())) {
            if (req.getPassword().length() < 6) {
                throw new BizException("密码至少 6 位");
            }
            exist.setPasswordHash(passwordEncoder.encode(req.getPassword()));
        }
        sysUserMapper.updateById(exist);
    }

    /**
     * 自己改个人信息：姓名与头像，只能改自己
     */
    public SysUser updateProfile(ProfileUpdateRequest req) {
        CurrentUser me = PermissionGuard.requireLogin();
        SysUser user = sysUserMapper.selectById(me.getUserId());
        if (user == null) {
            throw new BizException("用户不存在");
        }
        String avatar = req.getAvatar();
        // 只允许留空、预置头像标识，或不超过 300KB 的图片 dataURL，避免被塞进超大内容
        if (StringUtils.hasText(avatar)) {
            boolean preset = avatar.length() <= 8 && avatar.startsWith("g");
            boolean dataUrl = avatar.startsWith("data:image/") && avatar.length() <= 400_000;
            if (!preset && !dataUrl) {
                throw new BizException("头像格式不支持");
            }
        }
        user.setRealName(req.getRealName().trim());
        user.setAvatar(StringUtils.hasText(avatar) ? avatar : null);
        sysUserMapper.updateById(user);
        user.setPasswordHash(null);
        return user;
    }

    /**
     * 自己改密码：必须验原密码，改完当前 token 仍然有效
     */
    public void changeOwnPassword(ChangePasswordRequest req) {
        CurrentUser me = PermissionGuard.requireLogin();
        SysUser user = sysUserMapper.selectById(me.getUserId());
        if (user == null) {
            throw new BizException("用户不存在");
        }
        if (!passwordEncoder.matches(req.getOldPassword(), user.getPasswordHash())) {
            throw new BizException("原密码不对");
        }
        if (passwordEncoder.matches(req.getNewPassword(), user.getPasswordHash())) {
            throw new BizException("新密码不能和原密码一样");
        }
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        sysUserMapper.updateById(user);
    }

    /**
     * 管理员重置密码：密码由系统随机生成，不让人工指定，明文只返回这一次
     */
    public String resetPassword(Long id) {
        CurrentUser admin = PermissionGuard.requireAdmin();
        if (admin.getUserId().equals(id)) {
            // 自己的密码必须走修改密码，要先验原密码，不能绕过
            throw new BizException("改自己的密码请用「修改密码」，需要先填原密码");
        }
        SysUser exist = sysUserMapper.selectById(id);
        if (exist == null) {
            throw new BizException("用户不存在");
        }
        String plain = randomPassword();
        exist.setPasswordHash(passwordEncoder.encode(plain));
        sysUserMapper.updateById(exist);
        return plain;
    }

    /** 12 位随机密码，保证大小写字母与数字各至少一个 */
    private String randomPassword() {
        while (true) {
            StringBuilder sb = new StringBuilder(RESET_PWD_LENGTH);
            for (int i = 0; i < RESET_PWD_LENGTH; i++) {
                sb.append(PWD_CHARS.charAt(RANDOM.nextInt(PWD_CHARS.length())));
            }
            String pwd = sb.toString();
            boolean hasLower = pwd.chars().anyMatch(Character::isLowerCase);
            boolean hasUpper = pwd.chars().anyMatch(Character::isUpperCase);
            boolean hasDigit = pwd.chars().anyMatch(Character::isDigit);
            if (hasLower && hasUpper && hasDigit) {
                return pwd;
            }
        }
    }

    /**
     * 用户只停用、不删除，历史记录仍挂在该账号名下
     */
    public void changeStatus(Long id, Integer status) {
        CurrentUser admin = PermissionGuard.requireAdmin();
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态值不合法");
        }
        if (admin.getUserId().equals(id) && status == 0) {
            throw new BizException("不能停用当前登录账号");
        }
        SysUser exist = sysUserMapper.selectById(id);
        if (exist == null) {
            throw new BizException("用户不存在");
        }
        if (status == 0 && "admin".equals(exist.getRole())) {
            Long enabledAdmins = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getRole, "admin")
                    .eq(SysUser::getStatus, 1));
            if (enabledAdmins == null || enabledAdmins <= 1) {
                throw new BizException("至少保留一个启用状态的管理员");
            }
        }
        exist.setStatus(status);
        sysUserMapper.updateById(exist);
    }
}
