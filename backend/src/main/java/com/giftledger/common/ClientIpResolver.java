package com.giftledger.common;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * 取来源 IP：nginx 转发后原始 IP 在 X-Forwarded-For 第一段。
 *
 * 操作日志用它记「从哪来的」，登录限速不用它——这个头客户端能伪造，
 * 而且家用宽带、代理、隧道、基站会让同一个 IP 后面站着一群人。
 */
public final class ClientIpResolver {

    private static final int MAX_LEN = 64;

    private ClientIpResolver() {
    }

    /** 当前请求的来源 IP；不在请求线程里（如定时任务）时返回 null */
    public static String current() {
        try {
            ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
            return attrs == null ? null : from(attrs.getRequest());
        } catch (Exception e) {
            return null;
        }
    }

    public static String from(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (StringUtils.hasText(forwarded)) {
            String first = forwarded.split(",")[0].trim();
            if (StringUtils.hasText(first)) {
                return cut(first);
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (StringUtils.hasText(realIp)) {
            return cut(realIp.trim());
        }
        return cut(request.getRemoteAddr());
    }

    private static String cut(String ip) {
        return ip != null && ip.length() > MAX_LEN ? ip.substring(0, MAX_LEN) : ip;
    }
}
