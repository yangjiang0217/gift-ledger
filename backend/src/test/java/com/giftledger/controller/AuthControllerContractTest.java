package com.giftledger.controller;

import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.dto.LoginRequest;
import com.giftledger.dto.LoginResponse;
import com.giftledger.service.AuthService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 登录接口的对外契约：失败一律 HTTP 200 + 业务码，参数不合规给出人话，设备标识只认请求头。
 * 用 standaloneSetup 起 controller，不加载 Spring 容器、不连数据库。
 */
class AuthControllerContractTest {

    private AuthService authService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        authService = mock(AuthService.class);
        mvc = MockMvcBuilders.standaloneSetup(new AuthController(authService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 登录成功返回统一包装与令牌() throws Exception {
        LoginResponse resp = new LoginResponse();
        resp.setToken("token-abc");
        resp.setUsername("admin");
        resp.setRole("admin");
        resp.setMustChangePwd(false);
        when(authService.login(any())).thenReturn(resp);

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"Passw0rd!x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.message").value("success"))
                .andExpect(jsonPath("$.data.token").value("token-abc"))
                .andExpect(jsonPath("$.data.mustChangePwd").value(false));
    }

    @Test
    void 密码错误时HTTP仍是200业务码给401() throws Exception {
        when(authService.login(any())).thenThrow(new BizException(401, "账号或密码错误"));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("账号或密码错误"));
    }

    @Test
    void 账号锁定期间HTTP仍是200业务码给429() throws Exception {
        when(authService.login(any())).thenThrow(new BizException(429, "登录失败次数过多，请 5 分钟后再试"));

        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"Passw0rd!x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(429))
                .andExpect(jsonPath("$.message").value("登录失败次数过多，请 5 分钟后再试"));
    }

    @Test
    void 缺口令时不进业务层只返回字段提示() throws Exception {
        mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("密码不能为空"));

        verify(authService, org.mockito.Mockito.never()).login(any());
    }

    @Test
    void 请求体里的设备标识会被请求头覆盖() throws Exception {
        when(authService.login(any())).thenReturn(new LoginResponse());

        mvc.perform(post("/api/auth/login")
                        .header("X-Device-Id", "dev-from-header")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin\",\"password\":\"Passw0rd!x\",\"deviceId\":\"dev-from-body\"}"))
                .andExpect(status().isOk());

        ArgumentCaptor<LoginRequest> captor = ArgumentCaptor.forClass(LoginRequest.class);
        verify(authService).login(captor.capture());
        assertEquals("dev-from-header", captor.getValue().getDeviceId());
    }

    @Test
    void 没登录取当前用户返回401而不是500() throws Exception {
        reset(authService);
        when(authService.profile()).thenThrow(new BizException(401, "未登录或登录已过期"));

        mvc.perform(get("/api/auth/me"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(401))
                .andExpect(jsonPath("$.message").value("未登录或登录已过期"));
    }

    @Test
    void 保活接口只回包装不带数据() throws Exception {
        mvc.perform(get("/api/auth/keepalive"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
    }
}
