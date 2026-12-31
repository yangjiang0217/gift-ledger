package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.common.GlobalExceptionHandler;
import com.giftledger.entity.Contact;
import com.giftledger.service.ContactService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 对象接口契约：分页上限、默认只看启用、下拉只回前若干条、
 * 停用走 status 而不是删除，参数类型不对时给人话而不是「系统繁忙」。
 */
class ContactControllerContractTest {

    private ContactService contactService;
    private MockMvc mvc;

    @BeforeEach
    void setUp() {
        contactService = mock(ContactService.class);
        mvc = MockMvcBuilders.standaloneSetup(new ContactController(contactService))
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void 不带参数时默认第一页二十条且只要启用的() throws Exception {
        when(contactService.page(anyInt(), anyInt(), isNull(), anyBoolean()))
                .thenReturn(new Page<Contact>(1, 20));

        mvc.perform(get("/api/contacts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        verify(contactService).page(eq(1), eq(20), isNull(), eq(false));
    }

    @Test
    void 页码与条数越界时被夹回合法范围() throws Exception {
        when(contactService.page(anyInt(), anyInt(), isNull(), anyBoolean()))
                .thenReturn(new Page<Contact>(1, 100));

        mvc.perform(get("/api/contacts").param("pageNum", "0").param("pageSize", "500"))
                .andExpect(status().isOk());

        verify(contactService).page(eq(1), eq(100), isNull(), eq(false));

        mvc.perform(get("/api/contacts").param("pageSize", "-5"))
                .andExpect(status().isOk());
        verify(contactService).page(eq(1), eq(1), isNull(), eq(false));
    }

    @Test
    void 关键字与显示已停用都透传到业务层() throws Exception {
        when(contactService.page(anyInt(), anyInt(), any(), anyBoolean()))
                .thenReturn(new Page<Contact>(2, 24));

        mvc.perform(get("/api/contacts")
                        .param("pageNum", "2")
                        .param("pageSize", "24")
                        .param("keyword", "王")
                        .param("includeDisabled", "true"))
                .andExpect(status().isOk());

        verify(contactService).page(eq(2), eq(24), eq("王"), eq(true));
    }

    @Test
    void 下拉只回前若干条并透传关键字与条数() throws Exception {
        when(contactService.options(any(), anyInt())).thenReturn(List.of(new Contact()));

        mvc.perform(get("/api/contacts/options").param("keyword", "幸福").param("limit", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        verify(contactService).options(eq("幸福"), eq(5));
    }

    @Test
    void 按id取一位对象() throws Exception {
        Contact c = new Contact();
        c.setId(7L);
        c.setName("王五");
        when(contactService.detail(7L)).thenReturn(c);

        mvc.perform(get("/api/contacts/7"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.name").value("王五"));
    }

    @Test
    void 停用走status参数并且必须带() throws Exception {
        mvc.perform(put("/api/contacts/7/status").param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));
        verify(contactService).changeStatus(7L, 0);

        mvc.perform(put("/api/contacts/7/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("缺少必要参数「status」"));
    }

    @Test
    void 路径里的id和status写错时给的是参数格式提示() throws Exception {
        mvc.perform(put("/api/contacts/abc/status").param("status", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("参数「id」格式不正确"));

        mvc.perform(put("/api/contacts/7/status").param("status", "关闭"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("参数「status」格式不正确"));
    }

    @Test
    void 新建对象回新id业务层的拒绝原样返回() throws Exception {
        when(contactService.create(any())).thenReturn(12L);

        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"王五\",\"address\":\"幸福小区\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(12));
    }

    @Test
    void 同名校验不通过时把业务码带回去() throws Exception {
        when(contactService.create(any())).thenThrow(new BizException(400, "同名对象请填地址区分"));

        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"王五\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.message").value("同名对象请填地址区分"));
    }

    @Test
    void 请求体格式错了不落到系统繁忙() throws Exception {
        mvc.perform(post("/api/contacts")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{不是 json"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(400));

        verify(contactService, never()).create(any());
    }
}
