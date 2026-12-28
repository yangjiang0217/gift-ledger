package com.giftledger.security;

import com.giftledger.common.BizException;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.SysUserMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpMethod;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * JWT 鉴权拦截器：校验 token，解析后写入当前用户上下文
 */
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    /** 续期后的新 token 放在这个响应头里，前端拿到就替换本地存的 */
    public static final String RENEW_HEADER = "X-Refresh-Token";

    private final JwtUtil jwtUtil;
    private final SysUserMapper sysUserMapper;

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 跨域预检请求不携带 Authorization，必须放行交给 CORS 处理，否则前端跨域调用全部失败
        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            return true;
        }
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            throw new BizException(401, "未登录或登录已过期");
        }
        String token = header.substring(7);
        try {
            Claims claims = jwtUtil.parse(token);
            Long userId = Long.valueOf(claims.getSubject());
            String username = claims.get("username", String.class);
            String role = claims.get("role", String.class);
            // 停用要立刻生效：每次请求核一下账号还在不在、是不是启用状态
            SysUser user = sysUserMapper.selectById(userId);
            if (user == null || (user.getStatus() != null && user.getStatus() == 0)) {
                throw new BizException(401, "账号已停用，请联系管理员");
            }
            // 密码版本号对不上：说明改过密码或被重置过，这个 token 是改之前的，直接作废
            int curVersion = user.getPwdVersion() == null ? 0 : user.getPwdVersion();
            Integer tokenVersion = claims.get("pv", Integer.class);
            if ((tokenVersion == null ? 0 : tokenVersion) != curVersion) {
                throw new BizException(401, "密码已修改，请重新登录");
            }
            // 滑动续期：快到期了就换一个新的，放在响应头里让前端替换；角色顺手取库里的最新值
            if (jwtUtil.shouldRenew(claims)) {
                response.setHeader(RENEW_HEADER,
                        jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole(), curVersion));
            }
            UserContext.set(new CurrentUser(userId, username, role));
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            throw new BizException(401, "未登录或登录已过期");
        }
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler, Exception ex) {
        UserContext.clear();
    }
}
