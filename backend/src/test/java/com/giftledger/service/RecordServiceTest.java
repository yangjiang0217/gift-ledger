package com.giftledger.service;

import com.giftledger.common.BizException;
import com.giftledger.dto.RecordSaveRequest;
import com.giftledger.entity.Contact;
import com.giftledger.entity.GiftRecord;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.mapper.GiftRecordMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;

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
 * 记一笔的校验与留痕口径：金额、方向、借还子类型各自拦得住；
 * 编辑时没改动不写库、动了哪个字段就写哪个字段的旧值与新值。
 */
class RecordServiceTest {

    private GiftRecordMapper recordMapper;
    private ContactMapper contactMapper;
    private OpLogService opLogService;
    private RecordService service;

    private static final LocalDate DAY = LocalDate.of(2026, 10, 6);

    @BeforeEach
    void setUp() {
        recordMapper = Mockito.mock(GiftRecordMapper.class);
        contactMapper = Mockito.mock(ContactMapper.class);
        opLogService = Mockito.mock(OpLogService.class);
        service = new RecordService(recordMapper, contactMapper, opLogService);
        UserContext.set(new CurrentUser(1L, "admin", "admin"));

        Contact contact = new Contact();
        contact.setId(3L);
        contact.setName("张三");
        contact.setAddress("幸福小区 3-2-501");
        contact.setStatus(1);
        when(contactMapper.selectById(3L)).thenReturn(contact);
        when(recordMapper.insert(any(GiftRecord.class))).thenReturn(1);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private RecordSaveRequest gift(BigDecimal amount) {
        RecordSaveRequest req = new RecordSaveRequest();
        req.setContactId(3L);
        req.setRecordDate(DAY);
        req.setDirection("收到");
        req.setReason("结婚");
        req.setGiftCategory("现金");
        req.setAmount(amount);
        req.setVersion(0);
        return req;
    }

    private GiftRecord stored(long id, String kind, BigDecimal amount) {
        GiftRecord r = new GiftRecord();
        r.setId(id);
        r.setContactId(3L);
        r.setRecordKind(kind);
        r.setRecordDate(DAY);
        r.setDirection("收到");
        r.setReason("结婚");
        r.setGiftCategory("现金");
        r.setAmount(amount);
        r.setStatus(1);
        r.setVersion(0);
        return r;
    }

    @Test
    void 新增时金额为负直接拒() {
        BizException e = assertThrows(BizException.class, () -> service.create(gift(new BigDecimal("-1"))));
        assertEquals("金额不能是负数", e.getMessage());
    }

    @Test
    void 金额太小不落成零元账() {
        BizException e = assertThrows(BizException.class, () -> service.create(gift(new BigDecimal("0.001"))));
        assertEquals("金额太小，最少 0.01 元", e.getMessage());
    }

    @Test
    void 金额按分四舍五入后入库() {
        service.create(gift(new BigDecimal("700.005")));
        ArgumentCaptor<GiftRecord> saved = ArgumentCaptor.forClass(GiftRecord.class);
        verify(recordMapper).insert(saved.capture());
        assertEquals(new BigDecimal("700.01"), saved.getValue().getAmount());
        assertEquals(0, saved.getValue().getVersion());
        assertEquals(1, saved.getValue().getStatus());
    }

    @Test
    void 借还要选子类型并填金额() {
        RecordSaveRequest noSub = gift(new BigDecimal("500"));
        noSub.setRecordKind("debt");
        assertEquals("请选择借还类型",
                assertThrows(BizException.class, () -> service.create(noSub)).getMessage());

        RecordSaveRequest noAmount = gift(null);
        noAmount.setRecordKind("debt");
        noAmount.setDebtSubType("lend");
        assertEquals("借还记录要填金额",
                assertThrows(BizException.class, () -> service.create(noAmount)).getMessage());
    }

    @Test
    void 借还记录不保留人情字段() {
        RecordSaveRequest req = gift(new BigDecimal("2000"));
        req.setRecordKind("debt");
        req.setDebtSubType("lend");
        service.create(req);

        ArgumentCaptor<GiftRecord> saved = ArgumentCaptor.forClass(GiftRecord.class);
        verify(recordMapper).insert(saved.capture());
        GiftRecord r = saved.getValue();
        assertEquals("debt", r.getRecordKind());
        assertEquals("lend", r.getDebtSubType());
        // 方向、事由、礼品类型对借还无意义，一并清掉，免得混进人情统计
        assertEquals(null, r.getDirection());
        assertEquals(null, r.getReason());
        assertEquals(null, r.getGiftCategory());
    }

    @Test
    void 人情必须选方向且日期必填() {
        RecordSaveRequest noDirection = gift(new BigDecimal("500"));
        noDirection.setDirection(null);
        assertEquals("请选择方向（收到/送出）",
                assertThrows(BizException.class, () -> service.create(noDirection)).getMessage());

        RecordSaveRequest noDate = gift(new BigDecimal("500"));
        noDate.setRecordDate(null);
        assertEquals("请选择日期",
                assertThrows(BizException.class, () -> service.create(noDate)).getMessage());
    }

    @Test
    void 不能往停用的对象上记账() {
        Contact disabled = new Contact();
        disabled.setId(4L);
        disabled.setName("王五");
        disabled.setStatus(0);
        when(contactMapper.selectById(4L)).thenReturn(disabled);

        RecordSaveRequest req = gift(new BigDecimal("300"));
        req.setContactId(4L);
        BizException e = assertThrows(BizException.class, () -> service.create(req));
        assertEquals("该往来对象已停用，请换一个对象或先恢复启用", e.getMessage());
    }

    @Test
    void 编辑时一个字段都没改就不写库不记日志() {
        when(recordMapper.selectById(5L)).thenReturn(stored(5L, "gift", new BigDecimal("700.00")));

        RecordSaveRequest req = gift(new BigDecimal("700.00"));
        req.setId(5L);
        service.update(req);

        verify(recordMapper, never()).updateById(any(GiftRecord.class));
        verify(opLogService, never()).record(any(), any(), anyLong(), any());
    }

    @Test
    void 金额按数值比较200与200点00算没变() {
        when(recordMapper.selectById(5L)).thenReturn(stored(5L, "gift", new BigDecimal("200")));

        RecordSaveRequest req = gift(new BigDecimal("200.00"));
        req.setId(5L);
        service.update(req);

        verify(recordMapper, never()).updateById(any(GiftRecord.class));
    }

    @Test
    void 改金额日志写清是第几笔哪个对象的什么字段() {
        when(recordMapper.selectById(5L)).thenReturn(stored(5L, "gift", new BigDecimal("700.00")));
        when(recordMapper.selectById(5L))
                .thenReturn(stored(5L, "gift", new BigDecimal("700.00")),
                        stored(5L, "gift", new BigDecimal("600.00")));
        when(recordMapper.updateById(any(GiftRecord.class))).thenReturn(1);

        RecordSaveRequest req = gift(new BigDecimal("600"));
        req.setId(5L);
        service.update(req);

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.RECORD_UPDATE), eq("RECORD"), eq(5L), detail.capture());
        assertEquals("记录#5 对象#3 张三（幸福小区 3-2-501） 2026-10-06 修改：金额 ¥700 → ¥600", detail.getValue());
    }

    @Test
    void 编辑必须带版本号否则绕过乐观锁() {
        when(recordMapper.selectById(5L)).thenReturn(stored(5L, "gift", new BigDecimal("700.00")));

        RecordSaveRequest req = gift(new BigDecimal("600"));
        req.setId(5L);
        req.setVersion(null);
        assertEquals("缺少版本号，请刷新页面后重试",
                assertThrows(BizException.class, () -> service.update(req)).getMessage());
    }

    @Test
    void 已作废的记录要先恢复才能改() {
        GiftRecord voided = stored(5L, "gift", new BigDecimal("700.00"));
        voided.setStatus(0);
        when(recordMapper.selectById(5L)).thenReturn(voided);

        RecordSaveRequest req = gift(new BigDecimal("600"));
        req.setId(5L);
        assertEquals("这条记录已作废，恢复后才能修改",
                assertThrows(BizException.class, () -> service.update(req)).getMessage());
    }

    @Test
    void 人情与借还不能互转() {
        when(recordMapper.selectById(5L)).thenReturn(stored(5L, "gift", new BigDecimal("700.00")));

        RecordSaveRequest req = gift(new BigDecimal("700"));
        req.setId(5L);
        req.setRecordKind("debt");
        BizException e = assertThrows(BizException.class, () -> service.update(req));
        assertTrue(e.getMessage().contains("记录类型不能改"));
    }

    @Test
    void 重复作废不再写库与记日志() {
        GiftRecord voided = stored(5L, "gift", new BigDecimal("700.00"));
        voided.setStatus(0);
        when(recordMapper.selectById(5L)).thenReturn(voided);

        service.changeStatus(5L, 0);

        verify(recordMapper, never()).updateById(any(GiftRecord.class));
        verify(opLogService, never()).record(any(), any(), any(), any());
    }

    @Test
    void 作废与恢复各记一条日志() {
        GiftRecord live = stored(5L, "gift", new BigDecimal("700.00"));
        when(recordMapper.selectById(5L)).thenReturn(live);
        when(recordMapper.updateById(any(GiftRecord.class))).thenReturn(1);

        service.changeStatus(5L, 0);

        ArgumentCaptor<String> detail = ArgumentCaptor.forClass(String.class);
        verify(opLogService).record(eq(OpLogService.RECORD_VOID), eq("RECORD"), eq(5L), detail.capture());
        assertTrue(detail.getValue().startsWith("作废往来：记录#5"));
    }
}
