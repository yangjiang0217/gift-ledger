package com.giftledger.common;

import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * 来源 IP 取值：nginx 后面原始 IP 只在 X-Forwarded-For 第一段，
 * 但日志字段只有 64 位，超长要截断而不是让入库报错。
 */
class ClientIpResolverTest {

    private HttpServletRequest request(String forwarded, String realIp, String remote) {
        HttpServletRequest req = Mockito.mock(HttpServletRequest.class);
        when(req.getHeader("X-Forwarded-For")).thenReturn(forwarded);
        when(req.getHeader("X-Real-IP")).thenReturn(realIp);
        when(req.getRemoteAddr()).thenReturn(remote);
        return req;
    }

    @Test
    void 取转发头的第一段并去空格() {
        assertEquals("1.2.3.4", ClientIpResolver.from(request("1.2.3.4, 10.0.0.1, 172.16.0.1", null, "127.0.0.1")));
        assertEquals("8.8.8.8", ClientIpResolver.from(request(" 8.8.8.8 ", null, "127.0.0.1")));
    }

    @Test
    void 转发头为空时退到真实IP再退到socket地址() {
        assertEquals("9.9.9.9", ClientIpResolver.from(request(null, "9.9.9.9", "127.0.0.1")));
        assertEquals("127.0.0.1", ClientIpResolver.from(request("", null, "127.0.0.1")));
        assertEquals("10.0.0.9", ClientIpResolver.from(request("  ,  ", "  ", "10.0.0.9")));
    }

    @Test
    void 超长地址截到64位() {
        String longIp = "a".repeat(80);
        assertEquals(64, ClientIpResolver.from(request(null, null, longIp)).length());
    }

    @Test
    void 不在请求线程里返回null() {
        assertNull(ClientIpResolver.current());
        assertNull(ClientIpResolver.from(null));
    }
}
