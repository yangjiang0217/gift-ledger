package com.giftledger.security;

import com.giftledger.common.BizException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 角色权限：前端藏按钮只是体验，真正的拒绝必须在这里发生。
 */
class PermissionGuardTest {

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private CurrentUser user(long id, String username, String role) {
        return new CurrentUser(id, username, role);
    }

    @Test
    void 未登录一律401() {
        BizException e1 = assertThrows(BizException.class, PermissionGuard::requireLogin);
        assertEquals(401, e1.getCode());
        BizException e2 = assertThrows(BizException.class, PermissionGuard::requireAdmin);
        assertEquals(401, e2.getCode());
        BizException e3 = assertThrows(BizException.class, PermissionGuard::requireWritable);
        assertEquals(401, e3.getCode());
    }

    @Test
    void 只读用户不能写() {
        UserContext.set(user(3L, "viewer", "viewer"));
        BizException e = assertThrows(BizException.class, PermissionGuard::requireWritable);
        assertEquals(403, e.getCode());
        assertEquals("只读用户无权执行该操作", e.getMessage());
        // 只读用户也能读
        assertSame(UserContext.get(), PermissionGuard.requireLogin());
    }

    @Test
    void 普通用户可写但不能做管理员操作() {
        UserContext.set(user(2L, "luru", "normal"));
        PermissionGuard.requireWritable();
        BizException e = assertThrows(BizException.class, PermissionGuard::requireAdmin);
        assertEquals(403, e.getCode());
    }

    @Test
    void 管理员三个都放行() {
        CurrentUser admin = user(1L, "admin", "admin");
        UserContext.set(admin);
        assertSame(admin, PermissionGuard.requireLogin());
        assertSame(admin, PermissionGuard.requireWritable());
        assertSame(admin, PermissionGuard.requireAdmin());
        assertEquals(1L, UserContext.currentUserId());
    }

    @Test
    void 清理上下文后拿不到用户() {
        UserContext.set(user(1L, "admin", "admin"));
        UserContext.clear();
        assertEquals(null, UserContext.get());
        assertEquals(null, UserContext.currentUserId());
    }
}
