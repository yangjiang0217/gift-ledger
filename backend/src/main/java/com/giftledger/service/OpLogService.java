package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.ClientIpResolver;
import com.giftledger.common.LikeSql;
import com.giftledger.entity.OpLog;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.OpLogMapper;
import com.giftledger.mapper.SysUserMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.PermissionGuard;
import com.giftledger.security.UserContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 操作日志：所有写操作、登录、备份与导出都记一条。
 * 记日志失败不能影响业务本身，所以内部吞异常只打告警。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OpLogService {

    /** 操作编码，前端按这张表映射中文 */
    public static final String AUTH_LOGIN = "AUTH_LOGIN";
    public static final String AUTH_LOGIN_FAIL = "AUTH_LOGIN_FAIL";
    /** 登录失败过多被锁定：只记进入锁定态的那一次，不跟着每次失败刷屏 */
    public static final String AUTH_LOGIN_LOCK = "AUTH_LOGIN_LOCK";
    public static final String RECORD_CREATE = "RECORD_CREATE";
    public static final String RECORD_UPDATE = "RECORD_UPDATE";
    public static final String RECORD_DELETE = "RECORD_DELETE";
    public static final String RECORD_VOID = "RECORD_VOID";
    public static final String RECORD_RESTORE = "RECORD_RESTORE";
    public static final String RECORD_EXPORT = "RECORD_EXPORT";
    public static final String CONTACT_CREATE = "CONTACT_CREATE";
    public static final String CONTACT_UPDATE = "CONTACT_UPDATE";
    public static final String CONTACT_DELETE = "CONTACT_DELETE";
    public static final String CONTACT_DISABLE = "CONTACT_DISABLE";
    public static final String CONTACT_ENABLE = "CONTACT_ENABLE";
    public static final String USER_CREATE = "USER_CREATE";
    public static final String USER_UPDATE = "USER_UPDATE";
    public static final String USER_DISABLE = "USER_DISABLE";
    public static final String USER_ENABLE = "USER_ENABLE";
    public static final String USER_RESET_PASSWORD = "USER_RESET_PASSWORD";
    public static final String PROFILE_UPDATE = "PROFILE_UPDATE";
    public static final String PASSWORD_CHANGE = "PASSWORD_CHANGE";
    public static final String BACKUP_DOWNLOAD = "BACKUP_DOWNLOAD";
    public static final String RECORD_IMPORT = "RECORD_IMPORT";

    public static final int OK = 1;
    public static final int FAIL = 0;

    private final OpLogMapper opLogMapper;
    private final SysUserMapper sysUserMapper;

    /** 记录当前登录人的一次成功操作 */
    public void record(String action, String targetType, Long targetId, String detail) {
        CurrentUser user = UserContext.get();
        write(user == null ? null : user.getUserId(),
                user == null ? null : user.getUsername(),
                action, targetType, targetId, detail, OK);
    }

    /** 登录失败这类还没有登录态的，指定账号记录 */
    public void recordAnonymous(String username, String action, String detail, int result) {
        write(null, username, action, "AUTH", null, detail, result);
    }

    /** 登录成功时登录态还没进上下文，直接指定操作人 */
    public void recordAs(Long userId, String username, String action, String targetType,
                         Long targetId, String detail, int result) {
        write(userId, username, action, targetType, targetId, detail, result);
    }

    private void write(Long userId, String username, String action, String targetType,
                       Long targetId, String detail, int result) {
        try {
            OpLog opLog = new OpLog();
            opLog.setUserId(userId);
            opLog.setUsername(username);
            opLog.setRealName(realNameOf(userId));
            opLog.setAction(action);
            opLog.setTargetType(targetType);
            opLog.setTargetId(targetId);
            // 详情截断到 500 字，避免塞进整段备份内容之类的长文本
            opLog.setDetail(detail != null && detail.length() > 500 ? detail.substring(0, 500) : detail);
            opLog.setIp(currentIp());
            opLog.setResult(result);
            opLog.setCreatedAt(LocalDateTime.now());
            opLogMapper.insert(opLog);
        } catch (Exception e) {
            log.warn("写操作日志失败 action={} username={} detail={}", action, username, detail, e);
        }
    }

    private String realNameOf(Long userId) {
        if (userId == null) {
            return null;
        }
        try {
            SysUser user = sysUserMapper.selectById(userId);
            return user == null ? null : user.getRealName();
        } catch (Exception e) {
            return null;
        }
    }

    /** 取真实来源IP：统一走 ClientIpResolver，登录限速与日志用同一份口径 */
    private String currentIp() {
        return ClientIpResolver.current();
    }

    /** 日志只有管理员能看：里面有全家的操作痕迹 */
    public Page<OpLog> page(int pageNum, int pageSize, String keyword, String action,
                            String startDate, String endDate) {
        PermissionGuard.requireAdmin();

        LambdaQueryWrapper<OpLog> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(action)) {
            qw.eq(OpLog::getAction, action.trim());
        }
        if (StringUtils.hasText(keyword)) {
            String kw = LikeSql.escape(keyword.trim());
            qw.and(w -> w.like(OpLog::getUsername, kw)
                    .or().like(OpLog::getRealName, kw)
                    .or().like(OpLog::getDetail, kw)
                    .or().like(OpLog::getIp, kw));
        }
        LocalDate start = parseDate(startDate);
        if (start != null) {
            qw.ge(OpLog::getCreatedAt, start.atStartOfDay());
        }
        LocalDate end = parseDate(endDate);
        if (end != null) {
            // 结束日期包含当天，所以取次日零点之前
            qw.lt(OpLog::getCreatedAt, end.plusDays(1).atStartOfDay());
        }
        qw.orderByDesc(OpLog::getId);
        int size = Math.min(Math.max(pageSize, 1), 100);
        int num = Math.max(pageNum, 1);
        return opLogMapper.selectPage(new Page<>(num, size), qw);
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
