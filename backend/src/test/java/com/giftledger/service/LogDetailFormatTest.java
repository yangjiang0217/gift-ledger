package com.giftledger.service;

import com.giftledger.entity.Contact;
import com.giftledger.entity.GiftRecord;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.mapper.GiftRecordMapper;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.lang.reflect.Method;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 业务日志文案的样例与回归：对象、记录两类都要能看出「哪一个的哪个字段变成了什么」。
 * 标识一律用主键编号（姓名、地址、金额本身是可变的，不能拿来当标识）；
 * 一个字段都没改动时，差异清单必须为空——调用方据此既不写库也不记日志。
 */
class LogDetailFormatTest {

    @Test
    @SuppressWarnings("unchecked")
    void contactAndRecordDetailFormat() throws Exception {
        ContactMapper contactMapper = Mockito.mock(ContactMapper.class);
        OpLogService opLogService = Mockito.mock(OpLogService.class);
        ContactService contactService = new ContactService(contactMapper, opLogService);
        RecordService recordService = new RecordService(Mockito.mock(GiftRecordMapper.class),
                contactMapper, opLogService);

        Contact oldContact = contact(354L, "张清凤", "万源同学", null);
        Contact newContact = contact(354L, "张清芬", "万源中学", "长子家的礼");
        // 记录里查对象时统一返回改名前的快照，日志抬头就看当时的姓名地址
        Mockito.when(contactMapper.selectById(Mockito.any())).thenReturn(oldContact);

        Method contactChanges = ContactService.class
                .getDeclaredMethod("changeList", Contact.class, Contact.class);
        contactChanges.setAccessible(true);
        Method contactText = ContactService.class
                .getDeclaredMethod("describeUpdate", Contact.class, List.class);
        contactText.setAccessible(true);
        Method recordChanges = RecordService.class
                .getDeclaredMethod("recordChanges", GiftRecord.class, GiftRecord.class);
        recordChanges.setAccessible(true);
        Method recordText = RecordService.class
                .getDeclaredMethod("describeUpdate", GiftRecord.class, List.class);
        recordText.setAccessible(true);
        Method recordCreate = RecordService.class.getDeclaredMethod("describe", GiftRecord.class);
        recordCreate.setAccessible(true);

        List<String> c1Changes = (List<String>) contactChanges.invoke(contactService, oldContact, newContact);
        String c1 = (String) contactText.invoke(contactService, oldContact, c1Changes);
        List<String> c2Changes = (List<String>) contactChanges.invoke(contactService, oldContact, oldContact);

        GiftRecord rBefore = record(472L, 408L, "2023-09-20", "700.00", "结婚", "现金");
        GiftRecord rAfter = record(472L, 408L, "2023-09-21", "800.00", "结婚", "现金");
        List<String> r1Changes = (List<String>) recordChanges.invoke(recordService, rBefore, rAfter);
        String r1 = (String) recordText.invoke(recordService, rBefore, r1Changes);
        List<String> r2Changes = (List<String>) recordChanges.invoke(recordService, rBefore, rBefore);
        String r3 = (String) recordCreate.invoke(recordService,
                record(473L, 408L, "2023-10-01", "500.00", "满月", "红包"));

        String samples = "[对象改名+改地址+加备注] " + c1 + "\n"
                + "[对象没有改动→不写库不记日志，差异清单: " + c2Changes + "]\n"
                + "[记录改日期+改金额]    " + r1 + "\n"
                + "[记录没有改动→不写库不记日志，差异清单: " + r2Changes + "]\n"
                + "[记录新增]             " + r3 + "\n";

        // 样例落盘，方便直接贴出来看
        java.nio.file.Files.createDirectories(java.nio.file.Path.of("target"));
        java.nio.file.Files.writeString(java.nio.file.Path.of("target/log-detail-samples.txt"), samples,
                java.nio.charset.StandardCharsets.UTF_8);

        assertTrue(c1.startsWith("对象#354 张清凤（万源同学） 修改：姓名 张清凤 → 张清芬"));
        assertTrue(c1.contains("地址 万源同学 → 万源中学"));
        assertTrue(c1.contains("备注 （空） → 长子家的礼"));
        assertTrue(c2Changes.isEmpty(), "没有改动时差异清单必须为空，否则又会写出一条空日志");
        assertTrue(r1.startsWith("记录#472 对象#408 张清凤（万源同学） 2023-09-20 修改："));
        assertTrue(r1.contains("日期 2023-09-20 → 2023-09-21"));
        assertTrue(r1.contains("金额 ¥700 → ¥800"));
        assertTrue(r2Changes.isEmpty(), "没有改动时差异清单必须为空");
        assertTrue(r3.startsWith("记录#473 对象#408 "));
    }

    private Contact contact(Long id, String name, String address, String remark) {
        Contact c = new Contact();
        c.setId(id);
        c.setName(name);
        c.setAddress(address);
        c.setRemark(remark);
        c.setStatus(1);
        return c;
    }

    private GiftRecord record(Long id, Long contactId, String date, String amount,
                              String reason, String content) {
        GiftRecord r = new GiftRecord();
        r.setId(id);
        r.setContactId(contactId);
        r.setRecordKind("GIFT");
        r.setRecordDate(LocalDate.parse(date));
        r.setAmount(new BigDecimal(amount));
        r.setReason(reason);
        r.setGiftContent(content);
        r.setDirection("收礼");
        r.setStatus(1);
        return r;
    }
}
