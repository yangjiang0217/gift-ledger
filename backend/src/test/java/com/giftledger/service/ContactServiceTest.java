package com.giftledger.service;

import com.giftledger.common.BizException;
import com.giftledger.entity.Contact;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 往来对象的关键口径：同名要地址区分、同名同址拒重复建档、一个字段没改就不写库不记日志、
 * 停用/启用重复点不产生多余日志。
 */
class ContactServiceTest {

    private ContactMapper contactMapper;
    private OpLogService opLogService;
    private ContactService service;

    @BeforeEach
    void setUp() {
        contactMapper = Mockito.mock(ContactMapper.class);
        opLogService = Mockito.mock(OpLogService.class);
        service = new ContactService(contactMapper, opLogService);
        UserContext.set(new CurrentUser(1L, "admin", "admin"));
        when(contactMapper.selectList(any())).thenReturn(Collections.emptyList());
        when(contactMapper.insert(any(Contact.class))).thenReturn(1);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private Contact contact(Long id, String name, String address, String remark) {
        Contact c = new Contact();
        c.setId(id);
        c.setName(name);
        c.setAddress(address);
        c.setRemark(remark);
        return c;
    }

    @Test
    void 新增时地址留空存成空串并置为启用() {
        Contact req = contact(null, " 张三 ", null, null);
        when(contactMapper.selectList(any())).thenReturn(Collections.emptyList());

        service.create(req);

        ArgumentCaptor<Contact> saved = ArgumentCaptor.forClass(Contact.class);
        verify(contactMapper).insert(saved.capture());
        assertEquals("张三", saved.getValue().getName());
        assertEquals("", saved.getValue().getAddress());
        assertEquals(1, saved.getValue().getStatus());
        verify(opLogService).record(eq(OpLogService.CONTACT_CREATE), eq("CONTACT"), any(), any());
    }

    @Test
    void 已有同名对象时必须填地址() {
        when(contactMapper.selectList(any())).thenReturn(List.of(contact(9L, "张三", "旧地址", null)));

        BizException e = assertThrows(BizException.class, () -> service.create(contact(null, "张三", "  ", null)));
        assertEquals("已有同名对象，请填写地址用于区分", e.getMessage());
        verify(contactMapper, never()).insert(any(Contact.class));
    }

    @Test
    void 同名同地址拒绝重复建档() {
        when(contactMapper.selectList(any())).thenReturn(List.of(contact(9L, "张三", "幸福小区", null)));

        BizException e = assertThrows(BizException.class, () -> service.create(contact(null, "张三", "幸福小区", null)));
        assertTrue(e.getMessage().contains("同名同地址的对象已存在"));
    }

    @Test
    void 姓名超长提前说明而不是留给数据库报错() {
        Contact req = contact(null, "名".repeat(51), null, null);
        BizException e = assertThrows(BizException.class, () -> service.create(req));
        assertEquals("对象姓名最多 50 个字，现在有 51 个", e.getMessage());
    }

    @Test
    void 一个字段都没改就不写库也不记日志() {
        when(contactMapper.selectById(7L)).thenReturn(contact(7L, "张三", "幸福小区", "老备注"));

        service.update(contact(7L, "张三", "幸福小区", "老备注"));

        verify(contactMapper, never()).updateById(any(Contact.class));
        verify(opLogService, never()).record(any(), any(), anyLong(), any());
    }

    @Test
    void 只改备注时日志写清编号与旧新值() {
        Contact before = contact(7L, "张三", "幸福小区", null);
        Contact after = contact(7L, "张三", "幸福小区", "补一条备注");
        when(contactMapper.selectById(7L)).thenReturn(before, after);
        when(contactMapper.updateById(any(Contact.class))).thenReturn(1);

        service.update(contact(7L, "张三", "幸福小区", "补一条备注"));

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.CONTACT_UPDATE), eq("CONTACT"), eq(7L), detail.capture());
        assertEquals("对象#7 张三（幸福小区） 修改：备注 （空） → 补一条备注", detail.getValue());
    }

    @Test
    void 改名与改地址一起记两条差异抬头用改前的姓名地址() {
        Contact before = contact(7L, "张三", "旧地址", null);
        Contact after = contact(7L, "李四", "新地址", null);
        when(contactMapper.selectById(7L)).thenReturn(before, after);
        when(contactMapper.updateById(any(Contact.class))).thenReturn(1);

        service.update(contact(7L, "李四", "新地址", null));

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.CONTACT_UPDATE), eq("CONTACT"), eq(7L), detail.capture());
        assertEquals("对象#7 张三（旧地址） 修改：姓名 张三 → 李四；地址 旧地址 → 新地址", detail.getValue());
    }

    @Test
    void 状态没变就不重复写库与记日志() {
        Contact exist = contact(7L, "张三", "幸福小区", null);
        exist.setStatus(1);
        when(contactMapper.selectById(7L)).thenReturn(exist);

        service.changeStatus(7L, 1);

        verify(contactMapper, never()).updateById(any(Contact.class));
        verify(opLogService, never()).record(any(), any(), any(), any());
    }

    @Test
    void 停用对象会写一条停用日志() {
        Contact exist = contact(7L, "张三", "幸福小区", null);
        exist.setStatus(1);
        when(contactMapper.selectById(7L)).thenReturn(exist);
        when(contactMapper.updateById(any(Contact.class))).thenReturn(1);

        service.changeStatus(7L, 0);

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.CONTACT_DISABLE), eq("CONTACT"), eq(7L), detail.capture());
        assertEquals("停用对象：对象#7 张三（幸福小区）", detail.getValue());
        assertEquals(0, exist.getStatus());
    }

    @Test
    void 状态值不合法与对象不存在都给出明确提示() {
        BizException e1 = assertThrows(BizException.class, () -> service.changeStatus(7L, 2));
        assertEquals("状态值不合法", e1.getMessage());

        BizException e2 = assertThrows(BizException.class, () -> service.detail(404L));
        assertEquals("对象不存在", e2.getMessage());
    }
}
