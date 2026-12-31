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

import java.util.Set;

/**
 * JWT 鉴权拦截器：校验 token，解析后写入当前用户上下文
 */
@Component
@RequiredArgsConstructor
public class JwtInterceptor implements HandlerInterceptor {

    /** 续期后的新 token 放在这个响应头里，前端拿到就替换本地存的 */
    public static final String RENEW_HEADER = "X-Refresh-Token";

    /** 保活接口：只顺延 10 分钟短窗口，不算一次业务操作，不延长长窗口 */
    public static final String KEEPALIVE_PATH = "/api/auth/keepalive";

    /**
     * 「必须先改密码」期间还放行的接口：查自己是谁（前端要拿姓名做校验）、改密码本身、保活。
     * 其余业务接口一律拒，否则一个初始随机口令就能把礼簿翻个遍。
     */
    private static final Set<String> MUST_CHANGE_ALLOWED = Set.of(
            "/api/auth/me",
            KEEPALIVE_PATH,
            "/api/users/me/password");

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
            // 首登必须改密：初始口令、管理员重置的口令都只允许用来改密码，别的接口一概不放行
            if (user.getMustChangePwd() != null && user.getMustChangePwd() == 1
                    && !MUST_CHANGE_ALLOWED.contains(request.getRequestURI())) {
                throw new BizException(403, "首次登录请先修改密码");
            }
            // 滑动续期：快到期了就换一个新的，放在响应头里让前端替换
            //
            // 两层窗口：
            // 1. 短窗口 expireAt（10 分钟）——有请求（含保活）就顺延；
            // 2. 长窗口 au（4 小时）——只有真实业务操作才往后推，保活沿用旧值。
            // 所以“页面开着不操作”能撑住 10 分钟这一层，但最多 4 小时必须重新登录。
            if (jwtUtil.isActiveWindowExpired(claims)) {
                throw new BizException(401, "长时间未操作，请重新登录");
            }
            boolean keepAlive = KEEPALIVE_PATH.equals(request.getRequestURI());
            // 保活沿用旧的长窗口；业务请求把长窗口推到 now + 4 小时
            long activeUntil = keepAlive
                    ? jwtUtil.activeUntil(claims)
                    : System.currentTimeMillis() + jwtUtil.activeWindowMs();
            // 业务请求每次都要换发：只按短窗口阈值换的话，长窗口的顺延会落不了地
            //（剩余 6 分钟时做了业务操作却不换发，2 分钟后长窗口到点照样被踢）
            if (!keepAlive || jwtUtil.shouldRenew(claims)) {
                response.setHeader(RENEW_HEADER,
                        jwtUtil.generateToken(user.getId(), user.getUsername(), user.getRole(),
                                curVersion, activeUntil));
            }
            // 用户名和角色一律取库里的当前值：管理员改过角色，这个人手上的 token 还带着旧角色，
            // 光靠 token 里的 claim 判断会让降权一直不生效（滑动续期还会不断续发旧角色）
            UserContext.set(new CurrentUser(userId, user.getUsername(), user.getRole()));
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
