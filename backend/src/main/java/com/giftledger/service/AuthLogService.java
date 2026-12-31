package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.ClientIpResolver;
import com.giftledger.common.LikeSql;
import com.giftledger.entity.AuthLog;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.AuthLogMapper;
import com.giftledger.mapper.SysUserMapper;
import com.giftledger.security.PermissionGuard;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 登录日志：谁在什么时候尝试登录、成没成功。
 * 与业务操作日志分表存放，因为这张表只增不减，也不进备份包；
 * 记日志失败不能影响登录本身，所以内部吞异常只打告警。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthLogService {

    /** 操作编码，前端按这张表映射中文 */
    public static final String LOGIN = "AUTH_LOGIN";
    public static final String LOGIN_FAIL = "AUTH_LOGIN_FAIL";
    /** 登录失败过多被锁定：只记进入锁定态的那一次，不跟着每次失败刷屏 */
    public static final String LOGIN_LOCK = "AUTH_LOGIN_LOCK";

    public static final int OK = 1;
    public static final int FAIL = 0;

    private final AuthLogMapper authLogMapper;
    private final SysUserMapper sysUserMapper;

    /** 登录成功：此时登录态还没进上下文，操作人由调用方指定 */
    public void recordLogin(Long userId, String username, String detail) {
        write(userId, username, LOGIN, detail, OK);
    }

    /** 登录失败/锁定：没有登录态，只记尝试的账号 */
    public void recordFailed(String username, String action, String detail) {
        write(null, username, action, detail, FAIL);
    }

    private void write(Long userId, String username, String action, String detail, int result) {
        try {
            AuthLog row = new AuthLog();
            row.setUserId(userId);
            row.setUsername(username);
            row.setRealName(realNameOf(userId, username));
            row.setAction(action);
            // 详情截断到 500 字，和表字段对齐
            row.setDetail(detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail);
            row.setIp(ClientIpResolver.current());
            row.setResult(result);
            row.setCreatedAt(LocalDateTime.now());
            authLogMapper.insert(row);
        } catch (Exception e) {
            log.warn("写登录日志失败 action={} username={} detail={}", action, username, detail, e);
        }
    }

    /** 成功时按 id 取姓名；失败时按账号找，能对上就填上，对不上留空 */
    private String realNameOf(Long userId, String username) {
        try {
            SysUser user = userId != null
                    ? sysUserMapper.selectById(userId)
                    : (StringUtils.hasText(username)
                        ? sysUserMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                            .eq(SysUser::getUsername, username.trim()).last("limit 1"))
                        : null);
            return user == null ? null : user.getRealName();
        } catch (Exception e) {
            return null;
        }
    }

    /** 登录日志只有管理员能看 */
    public Page<AuthLog> page(int pageNum, int pageSize, String keyword, String action,
                              String startDate, String endDate) {
        PermissionGuard.requireAdmin();

        LambdaQueryWrapper<AuthLog> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(action)) {
            qw.eq(AuthLog::getAction, action.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = LikeSql.escape(keyword.trim());
            qw.and(w -> w.like(AuthLog::getUsername, kw)
                    .or().like(AuthLog::getRealName, kw)
                    .or().like(AuthLog::getDetail, kw)
                    .or().like(AuthLog::getIp, kw));
        }
        LocalDate start = parseDate(startDate);
        if (start != null) {
            qw.ge(AuthLog::getCreatedAt, start.atStartOfDay());
        }
        LocalDate end = parseDate(endDate);
        if (end != null) {
            // 结束日期包含当天，所以取次日零点之前
            qw.lt(AuthLog::getCreatedAt, end.plusDays(1).atStartOfDay());
        }
        qw.orderByDesc(AuthLog::getId);
        int size = Math.min(Math.max(pageSize, 1), 100);
        int num = Math.max(pageNum, 1);
        return authLogMapper.selectPage(new Page<>(num, size), qw);
    }

    private LocalDate parseDate(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
