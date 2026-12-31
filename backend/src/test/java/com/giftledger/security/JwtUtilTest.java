package com.giftledger.security;

import io.jsonwebtoken.Claims;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JWT 的窗口口径：短窗口决定多久换发，长窗口决定最久能撑多久，
 * 密码版本号变更后旧 token 必须能被识别出来作废。
 */
class JwtUtilTest {

    private static final String SECRET = "gift-ledger-test-secret-0123456789-0123456789";

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil();
        ReflectionTestUtils.setField(jwtUtil, "secret", SECRET);
        ReflectionTestUtils.setField(jwtUtil, "expirationMs", 600_000L);
        ReflectionTestUtils.setField(jwtUtil, "renewThresholdMs", 300_000L);
        ReflectionTestUtils.setField(jwtUtil, "activeWindowMs", 14_400_000L);
    }

    @Test
    void 生成的token带用户与密码版本号() {
        Claims claims = jwtUtil.parse(jwtUtil.generateToken(7L, "admin", "admin", 3));
        assertEquals("7", claims.getSubject());
        assertEquals("admin", claims.get("username"));
        assertEquals("admin", claims.get("role"));
        assertEquals(3, ((Number) claims.get("pv")).intValue());
    }

    @Test
    void 密码版本号缺省按0算() {
        Claims claims = jwtUtil.parse(jwtUtil.generateToken(7L, "luru", "normal", null));
        assertEquals(0, ((Number) claims.get("pv")).intValue());
    }

    @Test
    void 刚签发的不需要换发() {
        Claims claims = jwtUtil.parse(jwtUtil.generateToken(7L, "admin", "admin", 0));
        assertFalse(jwtUtil.shouldRenew(claims));
        assertFalse(jwtUtil.isActiveWindowExpired(claims));
    }

    @Test
    void 剩余不足换发阈值就要换发() {
        // 换发时短窗口从此刻重算，长窗口沿用调用方给的值
        long activeUntil = System.currentTimeMillis() + 3_600_000L;
        Claims claims = jwtUtil.parse(jwtUtil.generateToken(7L, "admin", "admin", 0, activeUntil));
        assertEquals(activeUntil, jwtUtil.activeUntil(claims));
        ReflectionTestUtils.setField(jwtUtil, "renewThresholdMs", 600_000L + 1);
        assertTrue(jwtUtil.shouldRenew(claims));
    }

    @Test
    void 长窗口到点即判过期() {
        Claims claims = jwtUtil.parse(
                jwtUtil.generateToken(7L, "admin", "admin", 0, System.currentTimeMillis() - 1000L));
        assertTrue(jwtUtil.isActiveWindowExpired(claims));
    }

    @Test
    void 老token没有长窗口字段时按刚活跃算() {
        // 升级瞬间的旧 token 不带 au，不能因为缺字段就把全体会话踢下线
        Claims claims = jwtUtil.parse(jwtUtil.generateToken(7L, "admin", "admin", 0));
        long activeUntil = jwtUtil.activeUntil(claims);
        assertTrue(activeUntil > System.currentTimeMillis());
    }

    @Test
    void 篡改过的token解析失败() {
        String token = jwtUtil.generateToken(7L, "admin", "admin", 0);
        String tampered = token.substring(0, token.length() - 3) + "abc";
        assertThrows(Exception.class, () -> jwtUtil.parse(tampered));
    }
}
