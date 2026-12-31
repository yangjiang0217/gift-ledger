package com.giftledger.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.common.BizException;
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

    @Override
    public LoginResponse login(LoginRequest request) {
        // 登录只拦字符不判强度：密码里有中文、空格、全角、表情时直接说清楚，别让人以为是记错了
        if (PasswordPolicy.hasIllegalLoginChar(request.getPassword())) {
            opLogService.recordAnonymous(request.getUsername() == null ? null : request.getUsername().trim(),
                    OpLogService.AUTH_LOGIN_FAIL, "登录失败：密码含非法字符", OpLogService.FAIL);
            throw new BizException(400, "密码只能用英文字母、数字和英文符号，不能有中文、空格、全角字符或表情");
        }
        SysUser user = sysUserMapper.selectOne(
                new LambdaQueryWrapper<SysUser>().eq(SysUser::getUsername, request.getUsername().trim()));

        if (user == null || !passwordEncoder.matches(request.getPassword(), user.getPasswordHash())) {
            // 不区分账号不存在还是密码错误，避免枚举账号
            opLogService.recordAnonymous(request.getUsername() == null ? null : request.getUsername().trim(),
                    OpLogService.AUTH_LOGIN_FAIL, "登录失败：账号或密码错误", OpLogService.FAIL);
            throw new BizException(401, "账号或密码错误");
        }

        if (user.getStatus() != null && user.getStatus() == 0) {
            // 账号停用后不再签发 token，旧 token 由鉴权拦截器拦下
            opLogService.recordAnonymous(user.getUsername(), OpLogService.AUTH_LOGIN_FAIL,
                    "登录失败：账号已停用", OpLogService.FAIL);
            throw new BizException(403, "账号已停用，请联系管理员");
        }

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
}
