package com.giftledger.security;

import com.giftledger.common.BizException;

/**
 * 角色权限校验
 */
public final class PermissionGuard {

    private PermissionGuard() {
    }

    /** 只要登录即可：改自己的头像、姓名、密码这类 */
    public static CurrentUser requireLogin() {
        CurrentUser user = UserContext.get();
        if (user == null) {
            throw new BizException(401, "未登录或登录已过期");
        }
        return user;
    }

    /** 必须为管理员 */
    public static CurrentUser requireAdmin() {
        CurrentUser user = UserContext.get();
        if (user == null) {
            throw new BizException(401, "未登录或登录已过期");
        }
        if (!user.isAdmin()) {
            throw new BizException(403, "无权执行该操作");
        }
        return user;
    }

    /** 允许写操作：admin / normal，viewer 禁止 */
    public static CurrentUser requireWritable() {
        CurrentUser user = UserContext.get();
        if (user == null) {
            throw new BizException(401, "未登录或登录已过期");
        }
        if ("viewer".equals(user.getRole())) {
            throw new BizException(403, "只读用户无权执行该操作");
        }
        return user;
    }
}
