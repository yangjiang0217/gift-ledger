package com.giftledger.service;

import com.giftledger.dto.DebtContactVO;
import com.giftledger.dto.DebtSummaryVO;
import com.giftledger.entity.Contact;
import com.giftledger.entity.GiftRecord;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.mapper.GiftRecordMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 借还余额的轧账口径：借出减收回、借入减偿还，净值正数是他欠我、负数是我欠他；
 * 排序按净值绝对值，结清的对象沉底。
 */
class DebtServiceTest {

    private GiftRecordMapper recordMapper;
    private ContactMapper contactMapper;
    private DebtService service;

    @BeforeEach
    void setUp() {
        recordMapper = Mockito.mock(GiftRecordMapper.class);
        contactMapper = Mockito.mock(ContactMapper.class);
        service = new DebtService(recordMapper, contactMapper);
    }

    private GiftRecord debt(long id, Long contactId, String sub, String amount, String date) {
        GiftRecord r = new GiftRecord();
        r.setId(id);
        r.setContactId(contactId);
        r.setRecordKind("debt");
        r.setDebtSubType(sub);
        r.setAmount(new BigDecimal(amount));
        r.setRecordDate(LocalDate.parse(date));
        r.setStatus(1);
        return r;
    }

    private Contact contact(long id, String name, String address) {
        Contact c = new Contact();
        c.setId(id);
        c.setName(name);
        c.setAddress(address);
        return c;
    }

    private void given(List<GiftRecord> records) {
        when(recordMapper.selectList(any())).thenReturn(records);
        when(contactMapper.selectBatchIds(any())).thenReturn(Arrays.asList(
                contact(1L, "张三", "幸福小区"),
                contact(2L, "李四", "和平里")));
    }

    @Test
    void 按对象轧出应收与应付() {
        given(Arrays.asList(
                debt(1L, 1L, "lend", "5000", "2026-09-01"),
                debt(2L, 1L, "collect", "2000", "2026-09-20"),
                debt(3L, 2L, "borrow", "3000", "2026-09-10"),
                debt(4L, 2L, "repay", "500", "2026-09-25")));

        DebtSummaryVO vo = service.summary();

        assertEquals(new BigDecimal("5000"), vo.getLendSum());
        assertEquals(new BigDecimal("2000"), vo.getCollectSum());
        assertEquals(new BigDecimal("3000"), vo.getBorrowSum());
        assertEquals(new BigDecimal("500"), vo.getRepaySum());
        assertEquals(new BigDecimal("3000"), vo.getReceivable());
        assertEquals(new BigDecimal("2500"), vo.getPayable());
        assertEquals(new BigDecimal("500"), vo.getNet());
        // 张三净欠我 3000，我欠李四 2500：一个欠我、一个我欠
        assertEquals(1, vo.getDebtorCount());
        assertEquals(1, vo.getCreditorCount());
    }

    @Test
    void 净值为负表示我欠对方() {
        given(Collections.singletonList(debt(1L, 2L, "borrow", "800", "2026-09-01")));

        DebtSummaryVO vo = service.summary();

        DebtContactVO item = vo.getContacts().get(0);
        assertEquals(new BigDecimal("-800"), item.getNet());
        assertEquals(0, vo.getDebtorCount());
        assertEquals(1, vo.getCreditorCount());
        assertEquals(new BigDecimal("-800"), vo.getNet());
    }

    @Test
    void 按净值绝对值排序结清对象排最后() {
        given(Arrays.asList(
                debt(1L, 1L, "lend", "100", "2026-09-01"),   // 收 100
                debt(2L, 2L, "borrow", "900", "2026-09-02"))); // 应付 900

        DebtSummaryVO vo = service.summary();

        List<DebtContactVO> list = vo.getContacts();
        assertEquals(2L, list.get(0).getContactId());
        assertEquals(1L, list.get(1).getContactId());
        assertEquals(new BigDecimal("-900"), list.get(0).getNet());
        assertEquals(new BigDecimal("100"), list.get(1).getNet());
    }

    @Test
    void 对象姓名地址回填另有兜底() {
        given(Collections.singletonList(debt(1L, 1L, "lend", "600", "2026-09-01")));

        DebtContactVO item = service.summary().getContacts().get(0);

        assertEquals("张三", item.getContactName());
        assertEquals("幸福小区", item.getContactAddress());
        assertEquals(1, item.getCount());
        assertEquals(LocalDate.of(2026, 9, 1), item.getLastDate());
    }

    @Test
    void 没有借还流水时全是零() {
        given(new ArrayList<>());

        DebtSummaryVO vo = service.summary();

        assertEquals(BigDecimal.ZERO, vo.getNet());
        assertEquals(0, vo.getDebtorCount());
        assertEquals(0, vo.getCreditorCount());
        assertEquals(0, vo.getContacts().size());
    }

    @Test
    void 未填金额的流水按零处理不炸() {
        GiftRecord r = debt(1L, 1L, "lend", "0", "2026-09-01");
        r.setAmount(null);
        given(Collections.singletonList(r));

        DebtSummaryVO vo = service.summary();

        assertEquals(BigDecimal.ZERO, vo.getReceivable());
        assertEquals(0, vo.getNet().signum());
    }
}
