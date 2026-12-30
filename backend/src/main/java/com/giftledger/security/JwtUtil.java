package com.giftledger.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 生成与解析
 */
@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    /** 有效期，毫秒 */
    @Value("${jwt.expiration-ms:600000}")
    private long expirationMs;

    /** 剩余不足这个毫秒数就换发新 token（滑动续期） */
    @Value("${jwt.renew-threshold-ms:300000}")
    private long renewThresholdMs;

    /**
     * 长窗口：真实业务操作能把登录态最长撑这么久。
     * 保活接口只续短窗口，不碰这个值，所以页面挂着不动也会到点下线。
     */
    @Value("${jwt.active-window-ms:14400000}")
    private long activeWindowMs;

    public long activeWindowMs() {
        return activeWindowMs;
    }

    private SecretKey key() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** 登录、改密码这类重建会话的场景：短窗口和长窗口都从此刻起算 */
    public String generateToken(Long userId, String username, String role, Integer pwdVersion) {
        return generateToken(userId, username, role, pwdVersion,
                System.currentTimeMillis() + activeWindowMs);
    }

    /**
     * 换发 token：短窗口一律从此刻重新起算，
     * 长窗口用调用方给的值——业务请求往后顺延，保活请求沿用旧值。
     */
    public String generateToken(Long userId, String username, String role, Integer pwdVersion,
                                long activeUntil) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        return Jwts.builder()
                .setSubject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", role)
                // 密码版本号：改过密码之后旧 token 就作废，多点登录的其它会话跟着下线
                .claim("pv", pwdVersion == null ? 0 : pwdVersion)
                // 长窗口到点时间：只有真实业务操作会把它往后推
                .claim("au", activeUntil)
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(key())
                .compact();
    }

    /** 长窗口到点时间；老 token 没有这个字段时按“刚活跃过”算，避免升级瞬间全体掉线 */
    public long activeUntil(Claims claims) {
        Object v = claims.get("au");
        return v instanceof Number ? ((Number) v).longValue()
                : System.currentTimeMillis() + activeWindowMs;
    }

    /** 长窗口是否已到点：到点就得重新登录，保活接口也续不回来 */
    public boolean isActiveWindowExpired(Claims claims) {
        return System.currentTimeMillis() > activeUntil(claims);
    }

    public Claims parse(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(key())
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /**
     * 滑动续期：token 还没过期、但剩余时间已经不足 renewThresholdMs，就该换一个新的
     */
    public boolean shouldRenew(Claims claims) {
        Date expiry = claims.getExpiration();
        return expiry != null && expiry.getTime() - System.currentTimeMillis() < renewThresholdMs;
    }
}
