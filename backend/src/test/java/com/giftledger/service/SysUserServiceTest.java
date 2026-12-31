package com.giftledger.service;

import com.giftledger.common.BizException;
import com.giftledger.common.PasswordPolicy;
import com.giftledger.dto.ChangePasswordRequest;
import com.giftledger.dto.ProfileUpdateRequest;
import com.giftledger.dto.UserSaveRequest;
import com.giftledger.entity.SysUser;
import com.giftledger.mapper.SysUserMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.JwtUtil;
import com.giftledger.security.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 账号维护口径：密码一律系统生成、明文只回一次且绝不进日志；
 * 内置 admin 不能降级也不能停用、账号名建好不能改、状态没变不写库不记日志。
 */
class SysUserServiceTest {

    private SysUserMapper sysUserMapper;
    private PasswordEncoder passwordEncoder;
    private OpLogService opLogService;
    private JwtUtil jwtUtil;
    private SysUserService service;

    @BeforeEach
    void setUp() {
        sysUserMapper = Mockito.mock(SysUserMapper.class);
        passwordEncoder = Mockito.mock(PasswordEncoder.class);
        opLogService = Mockito.mock(OpLogService.class);
        jwtUtil = Mockito.mock(JwtUtil.class);
        service = new SysUserService(sysUserMapper, passwordEncoder, opLogService, jwtUtil);
        UserContext.set(new CurrentUser(1L, "admin", "admin"));
        when(passwordEncoder.encode(anyString())).thenReturn("$2a$10$hash");
        when(sysUserMapper.insert(any(SysUser.class))).thenReturn(1);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private SysUser user(long id, String username, String realName, String role, int status) {
        SysUser u = new SysUser();
        u.setId(id);
        u.setUsername(username);
        u.setRealName(realName);
        u.setRole(role);
        u.setStatus(status);
        u.setPwdVersion(0);
        u.setMustChangePwd(0);
        return u;
    }

    private UserSaveRequest saveReq(String username, String realName, String role) {
        UserSaveRequest req = new UserSaveRequest();
        req.setUsername(username);
        req.setRealName(realName);
        req.setRole(role);
        return req;
    }

    @Test
    void 新建账号不许人工指定密码() {
        UserSaveRequest req = saveReq("luru", "张三", "normal");
        req.setPassword("Abc123456789");
        BizException e = assertThrows(BizException.class, () -> service.create(req));
        assertEquals("新建账号不用填密码，系统会自动生成一个", e.getMessage());
    }

    @Test
    void 账号重复要拦住而不是靠唯一索引报500() {
        when(sysUserMapper.selectCount(any())).thenReturn(1L);
        BizException e = assertThrows(BizException.class, () -> service.create(saveReq("admin", "张三", "normal")));
        assertEquals("账号已存在", e.getMessage());
        verify(sysUserMapper, never()).insert(any(SysUser.class));
    }

    @Test
    void 新建账号返回一次16位口令并要求首次登录改密() {
        when(sysUserMapper.selectCount(any())).thenReturn(0L);

        String plain = service.create(saveReq(" luru ", " 张三 ", "normal"));

        assertEquals(16, plain.length());
        assertTrue(PasswordPolicy.passes(plain, "luru", "张三"), "系统生成的口令自身必须能过策略");
        ArgumentCaptor<SysUser> saved = ArgumentCaptor.forClass(SysUser.class);
        verify(sysUserMapper).insert(saved.capture());
        assertEquals("luru", saved.getValue().getUsername());
        assertEquals("张三", saved.getValue().getRealName());
        assertEquals(1, saved.getValue().getMustChangePwd());

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.USER_CREATE), eq("USER"), any(), detail.capture());
        assertFalse(detail.getValue().contains(plain), "明文口令绝不能进日志");
    }

    @Test
    void 内置管理员不能被降级() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, "admin", "爸爸", "admin", 1));
        UserSaveRequest req = saveReq("admin", "爸爸", "viewer");
        req.setId(1L);
        BizException e = assertThrows(BizException.class, () -> service.update(req));
        assertEquals("内置管理员不能改成其他角色", e.getMessage());
        verify(sysUserMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void 账号名不能改() {
        when(sysUserMapper.selectById(2L)).thenReturn(user(2L, "luru", "张三", "normal", 1));
        UserSaveRequest req = saveReq("luru2", "张三", "normal");
        req.setId(2L);
        BizException e = assertThrows(BizException.class, () -> service.update(req));
        assertEquals("账号名不能改，需要换登录账号请新建一个账号", e.getMessage());
    }

    @Test
    void 编辑资料没变就不写库不记日志() {
        when(sysUserMapper.selectById(2L)).thenReturn(user(2L, "luru", "张三", "normal", 1));
        UserSaveRequest req = saveReq("luru", "张三", "normal");
        req.setId(2L);

        service.update(req);

        verify(sysUserMapper, never()).updateById(any(SysUser.class));
        verify(opLogService, never()).record(any(), any(), any(), any());
    }

    @Test
    void 改角色日志只写真正变了的角色() {
        when(sysUserMapper.selectById(2L)).thenReturn(user(2L, "luru", "张三", "normal", 1));
        when(sysUserMapper.updateById(any(SysUser.class))).thenReturn(1);
        UserSaveRequest req = saveReq("luru", "张三", "viewer");
        req.setId(2L);

        service.update(req);

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.USER_UPDATE), eq("USER"), eq(2L), detail.capture());
        assertEquals("账号#2 luru 修改：角色 录入 → 只读", detail.getValue());
    }

    @Test
    void 状态没变就不重复记一条停用日志() {
        when(sysUserMapper.selectById(2L)).thenReturn(user(2L, "luru", "张三", "normal", 1));

        service.changeStatus(2L, 1);

        verify(sysUserMapper, never()).updateById(any(SysUser.class));
        verify(opLogService, never()).record(any(), any(), any(), any());
    }

    @Test
    void 内置管理员不能停用也不能停用自己() {
        when(sysUserMapper.selectById(1L)).thenReturn(user(1L, "admin", "爸爸", "admin", 1));
        assertEquals("不能停用当前登录账号",
                assertThrows(BizException.class, () -> service.changeStatus(1L, 0)).getMessage());

        when(sysUserMapper.selectById(9L)).thenReturn(user(9L, "admin", "爸爸", "admin", 1));
        assertEquals("内置管理员不能停用",
                assertThrows(BizException.class, () -> service.changeStatus(9L, 0)).getMessage());
    }

    @Test
    void 至少保留一个启用的管理员() {
        when(sysUserMapper.selectById(3L)).thenReturn(user(3L, "mom", "妈妈", "admin", 1));
        when(sysUserMapper.selectCount(any())).thenReturn(1L);

        BizException e = assertThrows(BizException.class, () -> service.changeStatus(3L, 0));
        assertEquals("至少保留一个启用状态的管理员", e.getMessage());
    }

    @Test
    void 重置密码同样生成16位口令并让旧会话失效() {
        SysUser target = user(2L, "luru", "张三", "normal", 1);
        target.setPwdVersion(4);
        when(sysUserMapper.selectById(2L)).thenReturn(target);

        String plain = service.resetPassword(2L);

        assertEquals(16, plain.length());
        assertTrue(PasswordPolicy.passes(plain, "luru", "张三"));
        assertEquals(5, target.getPwdVersion());
        assertEquals(1, target.getMustChangePwd());
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.USER_RESET_PASSWORD), eq("USER"), eq(2L), detail.capture());
        assertFalse(detail.getValue().contains(plain));
    }

    @Test
    void 不能重置自己的密码() {
        BizException e = assertThrows(BizException.class, () -> service.resetPassword(1L));
        assertEquals("改自己的密码请用「修改密码」，需要先填原密码", e.getMessage());
    }

    @Test
    void 改自己密码要验原密码() {
        SysUser me = user(1L, "admin", "爸爸", "admin", 1);
        me.setPasswordHash("$2a$10$old");
        when(sysUserMapper.selectById(1L)).thenReturn(me);
        when(passwordEncoder.matches("wrong", "$2a$10$old")).thenReturn(false);

        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setOldPassword("wrong");
        req.setNewPassword("NewPass2026!");
        assertEquals("原密码不对",
                assertThrows(BizException.class, () -> service.changeOwnPassword(req)).getMessage());
    }

    @Test
    void 改自己密码成功后清掉首次改密标记并换发token() {
        SysUser me = user(1L, "admin", "爸爸", "admin", 1);
        me.setPasswordHash("$2a$10$old");
        me.setMustChangePwd(1);
        when(sysUserMapper.selectById(1L)).thenReturn(me);
        when(passwordEncoder.matches("OldPass2026!", "$2a$10$old")).thenReturn(true);
        when(passwordEncoder.matches("NewPass2026!", "$2a$10$old")).thenReturn(false);
        when(jwtUtil.generateToken(eq(1L), anyString(), anyString(), any())).thenReturn("new-token");

        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setOldPassword("OldPass2026!");
        req.setNewPassword("NewPass2026!");

        assertEquals("new-token", service.changeOwnPassword(req));
        assertEquals(0, me.getMustChangePwd());
        assertEquals(1, me.getPwdVersion());
        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.PASSWORD_CHANGE), eq("USER"), eq(1L), detail.capture());
        assertFalse(detail.getValue().contains("NewPass2026!"));
    }

    @Test
    void 新密码过弱时把违规项带回去给前端标红() {
        SysUser me = user(1L, "admin", "爸爸", "admin", 1);
        me.setPasswordHash("$2a$10$old");
        when(sysUserMapper.selectById(1L)).thenReturn(me);
        when(passwordEncoder.matches("OldPass2026!", "$2a$10$old")).thenReturn(true);

        ChangePasswordRequest req = new ChangePasswordRequest();
        req.setOldPassword("OldPass2026!");
        req.setNewPassword("123456");

        assertThrows(com.giftledger.common.PasswordPolicyException.class, () -> service.changeOwnPassword(req));
        verify(sysUserMapper, never()).updateById(any(SysUser.class));
    }

    @Test
    void 本人资料没改就不写日志且不回密码哈希() {
        SysUser me = user(1L, "admin", "爸爸", "admin", 1);
        me.setPasswordHash("$2a$10$secret");
        me.setAvatar("g3");
        when(sysUserMapper.selectById(1L)).thenReturn(me);

        ProfileUpdateRequest req = new ProfileUpdateRequest();
        req.setRealName("爸爸");
        req.setAvatar("g3");
        SysUser returned = service.updateProfile(req);

        assertNull(returned.getPasswordHash());
        verify(sysUserMapper, never()).updateById(any(SysUser.class));
        verify(opLogService, never()).record(any(), any(), any(), any());
    }

    @Test
    void 超大图片头像被拒() {
        SysUser me = user(1L, "admin", "爸爸", "admin", 1);
        when(sysUserMapper.selectById(1L)).thenReturn(me);

        ProfileUpdateRequest req = new ProfileUpdateRequest();
        req.setRealName("爸爸");
        req.setAvatar("data:image/png;base64," + "a".repeat(400_000));
        assertEquals("头像格式不支持",
                assertThrows(BizException.class, () -> service.updateProfile(req)).getMessage());
    }

    @Test
    void 列表接口把密码哈希清掉再返回() {
        SysUser u = user(2L, "luru", "张三", "normal", 1);
        u.setPasswordHash("$2a$10$secret");
        when(sysUserMapper.selectList(any())).thenReturn(new java.util.ArrayList<>(java.util.List.of(u)));

        assertNull(service.list().get(0).getPasswordHash());
        assertNotNull(u.getUsername());
    }

    @Test
    void 非管理员碰账号维护一律403() {
        UserContext.set(new CurrentUser(2L, "luru", "normal"));
        BizException e = assertThrows(BizException.class, () -> service.list());
        assertEquals(403, e.getCode());
    }
}
