package com.giftledger.controller;

import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.entity.SysUser;
import com.giftledger.service.SysUserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 账号接口契约：列表不带密码凭证、字段校验先拦住、路径参数类型问题给人话、业务码透传。
 */
class UserControllerContractTest {

    private SysUserService sysUserService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        sysUserService = mock(SysUserService.class);
        mvc = MockMvcBuilders.standaloneSetup(new UserController(sysUserService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 账号列表不带密码哈希与密码版本() throws Exception {
        SysUser user = new SysUser();
        user.setId(1L);
        user.setUsername("admin");
        user.setRealName("管理员");
        user.setRole("admin");
        user.setStatus(1);
        user.setPasswordHash("$2a$10$should-never-leak");
        user.setPwdVersion(3);
        when(sysUserService.list()).thenReturn(List.of(user));

        mvc.perform(get("/api/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data[0].username").value("admin"))
                .andExpect(jsonPath("$.data[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data[0].pwdVersion").doesNotExist());
    }

    @Test
    void 新建账号缺角色时给出字段提示() throws Exception {
        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"luru\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("角色不能为空"));

        verify(sysUserService, org.mockito.Mockito.never()).create(any());
    }

    @Test
    void 新建账号成功只回一次明文口令() throws Exception {
        when(sysUserService.create(any())).thenReturn("Ab3$kLm9Qz1");

        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"luru\",\"role\":\"normal\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("Ab3$kLm9Qz1"));
    }

    @Test
    void 密码不该从保存接口传进来() throws Exception {
        when(sysUserService.create(any()))
                .thenThrow(new BizException(400, "新建账号的密码由系统生成，不要在这里传密码"));

        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"luru\",\"role\":\"normal\",\"password\":\"Passw0rd!x\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("新建账号的密码由系统生成，不要在这里传密码"));
    }

    @Test
    void 角色取值非法时拒绝() throws Exception {
        mvc.perform(post("/api/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"luru\",\"role\":\"root\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("角色取值非法"));
    }

    @Test
    void 路径id不是数字时提示参数格式() throws Exception {
        mvc.perform(put("/api/users/abc/status").param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("参数「id」格式不正确"));
    }
}
