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

    private SecretKey key() {
        return Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateToken(Long userId, String username, String role, Integer pwdVersion) {
        Date now = new Date();
        Date expiry = new Date(now.getTime() + expirationMs);
        return Jwts.builder()
                .setSubject(String.valueOf(userId))
                .claim("username", username)
                .claim("role", role)
                // 密码版本号：改过密码之后旧 token 就作废，多点登录的其它会话跟着下线
                .claim("pv", pwdVersion == null ? 0 : pwdVersion)
                .setIssuedAt(now)
                .setExpiration(expiry)
                .signWith(key())
                .compact();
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
