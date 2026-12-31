package com.giftledger.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.common.BizException;
import com.giftledger.common.LoginAttemptGuard;
import com.giftledger.common.PasswordPolicy;
import com.giftledger.dto.LoginRequest;
import com.giftledger.dto.LoginResponse;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.SysUserMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.JwtUtil;
import com.giftledger.security.UserContext;
import com.giftledger.service.AuthService;
import com.giftledger.service.OpLogService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final SysUserMapper sysUserMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final OpLogService opLogService;
    private final LoginAttemptGuard loginAttemptGuard;

    @Override
    public LoginResponse login(LoginRequest request) {
        String username = request.getUsername() == null ? null : request.getUsername().trim();
        String deviceId = LoginAttemptGuard.sanitizeDeviceId(request.getDeviceId());

        // 先查这三层是不是已经把人挡住了：账号锁、设备锁、全站拖慢
        long accountLock = loginAttemptGuard.accountLockRemaining(username);
        if (accountLock > 0) {
            recordLockHit("账号:" + username);
            throw new BizException(429, "登录失败次数过多，请 " + minutes(accountLock) + "后再试");
        }
        long deviceLock = loginAttemptGuard.deviceLockRemaining(deviceId);
        if (deviceLock > 0) {
            recordLockHit("设备");
            throw new BizException(429, "登录失败次数过多，请 " + minutes(deviceLock) + "后再试");
        }

        // 登录只拦字符不判强度：密码里有中文、空格、全角、表情时直接说清楚，别让人以为是记错了
        // 这类不算“猜密码”，只计设备与全站，不锁账号，免得有人随手输错就把家人账号锁住
        if (PasswordPolicy.hasIllegalLoginChar(request.getPassword())) {
            LoginAttemptGuard.Outcome outcome = loginAttemptGuard.failWithoutAccount(deviceId);
            recordLockIfAny(outcome, username, "密码含非法字符");
            opLogService.recordAnonymous(username,
                    OpLogService.AUTH_LOGIN_FAIL, "登录失败：密码含非法字符", OpLogService.FAIL);
            throw new BizException(400, illegalCharMessage(outcome));
        }
        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, request.getUsername().trim()));

        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            // 不区分账号不存在还是密码错误，避免枚举账号
            LoginAttemptGuard.Outcome outcome = loginAttemptGuard.fail(username, deviceId);
            recordLockIfAny(outcome, username, "账号或密码错误");
            opLogService.recordAnonymous(username,
                    OpLogService.AUTH_LOGIN_FAIL, "登录失败：账号或密码错误", OpLogService.FAIL);
            // 全站失败太多时按阶梯拖慢，把爆破速率压下来；拖到超过前端超时的那一档直接告知等待时间
            if (outcome.delayTooLong()) {
                throw new BizException(429, "登录失败次数过多，请 " + outcome.delaySeconds() + " 秒后再试");
            }
            delayBeforeReject(outcome.delaySeconds());
            throw new BizException(401, "账号或密码错误");
        }

        if (user.getStatus() != null && user.getStatus() == 0) {
            // 账号停用后不再签发 token，旧 token 由鉴权拦截器拦下
            opLogService.recordAnonymous(user.getUsername(), OpLogService.AUTH_LOGIN_FAIL,
                    "登录失败：账号已停用", OpLogService.FAIL);
            throw new BizException(403, "账号已停用，请联系管理员");
        }

        // 登录成功：账号与设备计数清零，全站失败计数也归零
        loginAttemptGuard.success(username, deviceId);

        String token = jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole(), user.getPwdVersion());

        LoginResponse resp = new LoginResponse();
        resp.setToken(token);
        resp.setUserId(user.getId());
        resp.setUsername(user.getUsername());
        resp.setRealName(user.getRealName());
        resp.setRole(user.getRole());
        resp.setAvatar(user.getAvatar());
        // 首登必须改密：前端拿到这个标记直接跳改密码页，别让人先看到账本
        resp.setMustChangePwd(isMustChangePwd(user));
        opLogService.recordAs(user.getId(), user.getUsername(), OpLogService.AUTH_LOGIN, "AUTH",
                user.getId(), "登录成功", OpLogService.OK);
        return resp;
    }

    @Override
    public LoginResponse profile() {
        CurrentUser cur = UserContext.get();
        if (cur == null || cur.getUserId() == null) {
            throw new BizException(401, "未登录或登录已过期");
        }
        SysUser user = sysUserMapper.selectById(cur.getUserId());
        if (user == null) {
            throw new BizException(401, "账号不存在");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BizException(403, "账号已停用，请联系管理员");
        }
        LoginResponse resp = new LoginResponse();
        resp.setUserId(user.getId());
        resp.setUsername(user.getUsername());
        resp.setRealName(user.getRealName());
        resp.setRole(user.getRole());
        resp.setAvatar(user.getAvatar());
        resp.setMustChangePwd(isMustChangePwd(user));
        return resp;
    }

    /** 库里是 tinyint，对外统一成布尔，前端不用记 1/0 的口径 */
    private boolean isMustChangePwd(SysUser user) {
        return user.getMustChangePwd() != null && user.getMustChangePwd() == 1;
    }

    private String minutes(long seconds) {
        long min = Math.max(1, (seconds + 59) / 60);
        return min + " 分钟";
    }

    private String illegalCharMessage(LoginAttemptGuard.Outcome outcome) {
        if (outcome.locked()) {
            return "登录失败次数过多，请 " + minutes(outcome.lockedSeconds()) + "后再试";
        }
        return "密码只能用英文字母、数字和英文符号，不能有中文、空格、全角字符或表情";
    }

    /** 进入锁定态时记一条，供事后查「什么时候被谁刷过」；每次失败都记会刷屏 */
    private void recordLockIfAny(LoginAttemptGuard.Outcome outcome, String username, String reason) {
        if (!outcome.locked()) {
            return;
        }
        opLogService.recordAnonymous(username, OpLogService.AUTH_LOGIN_LOCK,
                "登录失败：" + reason + "，次数过多，锁定 " + minutes(outcome.lockedSeconds()),
                OpLogService.FAIL);
    }

    /** 锁定期间又被尝试：低频记一条，事后能看出「被刷了多久」，又不至于把日志刷爆 */
    private void recordLockHit(String who) {
        if (loginAttemptGuard.shouldLogLockHit(who)) {
            opLogService.recordAnonymous(null, OpLogService.AUTH_LOGIN_LOCK,
                    "锁定期间仍尝试登录（已拒绝）：" + who, OpLogService.FAIL);
        }
    }

    /**
     * 全站失败过多时按阶梯拖慢。真睡要占一个名额，拿不到名额说明现在睡着的请求已经到上限，
     * 直接 429 告知等待，不排着队睡——否则并发一冲，Tomcat 线程就被睡满了。
     */
    private void delayBeforeReject(long seconds) {
        if (seconds <= 0) {
            return;
        }
        if (!loginAttemptGuard.tryAcquireDelaySlot()) {
            throw new BizException(429, "登录请求太频繁，请 " + seconds + " 秒后再试");
        }
        try {
            Thread.sleep(seconds * 1000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            loginAttemptGuard.releaseDelaySlot();
        }
    }
}
