package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.common.BizException;
import com.giftledger.common.PasswordPolicy;
import com.giftledger.common.PasswordPolicyException;
import com.giftledger.dto.ChangePasswordRequest;
import com.giftledger.dto.ProfileUpdateRequest;
import com.giftledger.dto.UserSaveRequest;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.SysUserMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.JwtUtil;
import com.giftledger.security.PermissionGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class SysUserService {

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final OpLogService opLogService;
    private final JwtUtil jwtUtil;

    /** 随机密码用的字符集：去掉 0O1lI 这类容易看错的 */
    private static final String PWD_CHARS = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();
    /** 随机密码长度：16 位，家人手抄一次即可，同时远超 12 位下限 */
    private static final int RESET_PWD_LENGTH = 16;
    /** 生成随机密码时最多重试次数，防止策略与字符集互相打脸导致死循环 */
    private static final int RANDOM_MAX_TRIES = 200;

    /** 初始化时内置的管理员账号，改角色或停用会把自己锁在门外，一律不许动 */
    private static final String BUILTIN_ADMIN = "admin";

    private boolean isBuiltinAdmin(SysUser user) {
        return user != null && BUILTIN_ADMIN.equals(user.getUsername());
    }

    public List<SysUser> list() {
        PermissionGuard.requireAdmin();
        List<SysUser> users = sysUserMapper.selectList(
                new LambdaQueryWrapper<SysUser>().orderByAsc(SysUser::getId));
        users.forEach(u -> u.setPasswordHash(null));
        return users;
    }

    /**
     * 新建账号：密码不由人工指定，统一系统随机生成，明文只在这一次返回给管理员转告本人
     */
    public String create(UserSaveRequest req) {
        PermissionGuard.requireAdmin();
        // 建号和改密码分开：建号只填账号、姓名、角色，密码由系统生成
        if (StringUtils.hasText(req.getPassword())) {
            throw new BizException("新建账号不用填密码，系统会自动生成一个");
        }
        String username = req.getUsername() == null ? "" : req.getUsername().trim();
        if (!StringUtils.hasText(username)) {
            throw new BizException("账号不能为空");
        }
        // 库里两个字段都是 varchar(50)，超了只会抛 500「系统繁忙」，这里说清楚
        if (username.length() > 50) {
            throw new BizException("账号最多 50 个字符，现在有 " + username.length() + " 个");
        }
        String realName = req.getRealName() == null ? "" : req.getRealName().trim();
        if (!StringUtils.hasText(realName)) {
            throw new BizException("姓名不能为空");
        }
        if (realName.length() > 50) {
            throw new BizException("姓名最多 50 个字符，现在有 " + realName.length() + " 个");
        }
        Long exists = sysUserMapper.selectCount(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, username));
        if (exists != null && exists > 0) {
            throw new BizException("账号已存在");
        }
        SysUser user = new SysUser();
        user.setUsername(username);
        // 随机密码，和重置密码同一套规则；明文不进日志，只回给管理员这一次
        String plain = randomPassword();
        user.setPasswordHash(passwordEncoder.encode(plain));
        user.setRealName(realName);
        user.setRole(req.getRole());
        sysUserMapper.insert(user);
        opLogService.record(OpLogService.USER_CREATE, "USER", user.getId(),
                "新增账号 " + user.getUsername() + "（" + safe(user.getRealName()) + "·" + roleLabel(user.getRole()) + "），初始密码由系统生成");
        return plain;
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
        if (isBuiltinAdmin(exist) && !"admin".equals(req.getRole())) {
            // 内置管理员一旦被降级，用户管理、备份下载这些入口就再没人能打开
            throw new BizException("内置管理员不能改成其他角色");
        }
        // 账号名是登录凭据，建好就不再改：原来这里静默忽略，前端提示保存成功、其实没变
        String wantName = req.getUsername() == null ? "" : req.getUsername().trim();
        if (StringUtils.hasText(wantName) && !wantName.equals(exist.getUsername())) {
            throw new BizException("账号名不能改，需要换登录账号请新建一个账号");
        }
        String realName = req.getRealName() == null ? "" : req.getRealName().trim();
        if (!StringUtils.hasText(realName)) {
            throw new BizException("姓名不能为空");
        }
        if (realName.length() > 50) {
            throw new BizException("姓名最多 50 个字符，现在有 " + realName.length() + " 个");
        }
        // 编辑资料只改姓名和角色，改密码是另一件事：走「重置密码」，那里会顺带把人踢下线
        if (StringUtils.hasText(req.getPassword())) {
            throw new BizException("编辑资料不改密码，要改密码请用「重置密码」");
        }
        String oldRealName = exist.getRealName();
        String oldRole = exist.getRole();
        exist.setRealName(realName);
        exist.setRole(isBuiltinAdmin(exist) ? "admin" : req.getRole());
        if (sysUserMapper.updateById(exist) == 0) {
            throw new BizException("账号刚被其他人改过，请刷新后再试");
        }
        // 日志写清哪一项从什么变成了什么，只看一句「修改账号」看不出改动
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(oldRealName, exist.getRealName())) {
            changes.add("姓名 " + safe(oldRealName) + " → " + safe(exist.getRealName()));
        }
        if (!Objects.equals(oldRole, exist.getRole())) {
            changes.add("角色 " + roleLabel(oldRole) + " → " + roleLabel(exist.getRole()));
        }
        String head = "账号 " + exist.getUsername();
        opLogService.record(OpLogService.USER_UPDATE, "USER", exist.getId(),
                changes.isEmpty() ? head + "：保存时没有改动任何字段" : head + "：" + String.join("；", changes));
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
        String oldRealName = user.getRealName();
        String oldAvatar = user.getAvatar();
        user.setRealName(req.getRealName().trim());
        user.setAvatar(StringUtils.hasText(avatar) ? avatar : null);
        sysUserMapper.updateById(user);
        // 头像可能是几百 KB 的图片串，日志里只写改没改、不写内容
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(oldRealName, user.getRealName())) {
            changes.add("姓名 " + safe(oldRealName) + " → " + safe(user.getRealName()));
        }
        if (!Objects.equals(StringUtils.hasText(oldAvatar) ? oldAvatar : null,
                StringUtils.hasText(user.getAvatar()) ? user.getAvatar() : null)) {
            changes.add(avatarLabel(oldAvatar) + " → " + avatarLabel(user.getAvatar()));
        }
        opLogService.record(OpLogService.PROFILE_UPDATE, "USER", user.getId(),
                changes.isEmpty() ? "个人信息：保存时没有改动任何字段" : "个人信息：" + String.join("；", changes));
        user.setPasswordHash(null);
        return user;
    }

    /**
     * 自己改密码：必须验原密码。
     * 版本号 +1 会把别处登录的会话全部踢下线，当前这一处换发一个新 token 继续用，
     * 所以这里返回新 token 交给前端替换。
     */
    public String changeOwnPassword(ChangePasswordRequest req) {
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
        // 强度校验：长度、字符类别、键盘连排、连续数字/字母、重复块等，违规项带位置回给前端标红
        List<PasswordPolicy.Violation> violations =
                PasswordPolicy.check(req.getNewPassword(), user.getUsername(), user.getRealName());
        if (!violations.isEmpty()) {
            throw new PasswordPolicyException(violations);
        }
        user.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        user.setPwdVersion(nextPwdVersion(user.getPwdVersion()));
        sysUserMapper.updateById(user);
        // 只记“改过密码”，绝不留明文
        opLogService.record(OpLogService.PASSWORD_CHANGE, "USER", user.getId(),
                "修改本人密码：" + safe(user.getUsername()) + "，其它已登录的会话下线");
        return jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole(), user.getPwdVersion());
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
        // 被重置的人，之前登录的会话全部作废，得用新密码重新登录
        exist.setPwdVersion(nextPwdVersion(exist.getPwdVersion()));
        sysUserMapper.updateById(exist);
        // 随机密码本身不进日志，只记给谁重置过
        opLogService.record(OpLogService.USER_RESET_PASSWORD, "USER", exist.getId(),
                "重置账号密码：" + safe(exist.getUsername()) + "（" + safe(exist.getRealName()) + "），已登录会话下线");
        return plain;
    }

    /** 密码版本号：每次改密码/被重置都 +1，旧 token 里的版本号对不上就失效 */
    private Integer nextPwdVersion(Integer current) {
        return (current == null ? 0 : current) + 1;
    }

    /** 16 位随机密码，保证大小写字母与数字各至少一个，并且必须能通过口令策略 */
    private String randomPassword() {
        for (int tryIndex = 0; tryIndex < RANDOM_MAX_TRIES; tryIndex++) {
            StringBuilder sb = new StringBuilder(RESET_PWD_LENGTH);
            for (int i = 0; i < RESET_PWD_LENGTH; i++) {
                sb.append(PWD_CHARS.charAt(RANDOM.nextInt(PWD_CHARS.length())));
            }
            String pwd = sb.toString();
            boolean hasLower = pwd.chars().anyMatch(Character::isLowerCase);
            boolean hasUpper = pwd.chars().anyMatch(Character::isUpperCase);
            boolean hasDigit = pwd.chars().anyMatch(Character::isDigit);
            // 随机串也可能偶然撞上 abc、qwe、111 这类模式，交给策略过一遍，不合规就重来
            if (hasLower && hasUpper && hasDigit && PasswordPolicy.passes(pwd, null, null)) {
                return pwd;
            }
        }
        throw new BizException("随机密码生成失败，请重试");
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
        if (status == 0 && isBuiltinAdmin(exist)) {
            throw new BizException("内置管理员不能停用");
        }
        if (status == 0 && "admin".equals(exist.getRole())) {
            Long enabledAdmins = sysUserMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getRole, "admin")
                    .eq(SysUser::getStatus, 1));
            if (enabledAdmins == null || enabledAdmins <= 1) {
                throw new BizException("至少保留一个启用状态的管理员");
            }
        }
        // 已经是这个状态就别再写库、也别再记一条日志
        if (exist.getStatus() != null && exist.getStatus().equals(status)) {
            return;
        }
        exist.setStatus(status);
        if (sysUserMapper.updateById(exist) == 0) {
            throw new BizException("账号刚被其他人改过，请刷新后再试");
        }
        opLogService.record(status == 0 ? OpLogService.USER_DISABLE : OpLogService.USER_ENABLE, "USER", exist.getId(),
                (status == 0 ? "停用账号：" : "启用账号：") + safe(exist.getUsername()) + "（" + safe(exist.getRealName()) + "）");
    }

    private String safe(String text) {
        return StringUtils.hasText(text) ? text : "-";
    }

    private String roleLabel(String role) {
        if ("admin".equals(role)) {
            return "管理员";
        }
        if ("viewer".equals(role)) {
            return "只读";
        }
        return "录入";
    }

    /** 头像只记类型，dataURL 太长不能进日志 */
    private String avatarLabel(String avatar) {
        if (!StringUtils.hasText(avatar)) {
            return "头像清空";
        }
        return avatar.startsWith("data:image/") ? "头像换成本人照片" : "头像换成预置配色 " + avatar;
    }
}
