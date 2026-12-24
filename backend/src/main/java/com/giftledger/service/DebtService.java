package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.dto.DebtContactVO;
import com.giftledger.dto.DebtSummaryVO;
import com.giftledger.entity.Contact;
import com.giftledger.entity.GiftRecord;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.mapper.GiftRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 借还：亲友之间只算流水与余额，不算利息、不做逐笔配对。
 * 余额一律实时算，不冗余存字段，免得编辑或作废后对不上。
 */
@Service
@RequiredArgsConstructor
public class DebtService {

    private final GiftRecordMapper recordMapper;
    private final ContactMapper contactMapper;

    public DebtSummaryVO summary() {
        List<GiftRecord> records = recordMapper.selectList(new LambdaQueryWrapper<GiftRecord>()
                .eq(GiftRecord::getStatus, 1)
                .eq(GiftRecord::getRecordKind, RecordService.KIND_DEBT)
                .orderByAsc(GiftRecord::getRecordDate)
                .orderByAsc(GiftRecord::getId));

        DebtSummaryVO vo = new DebtSummaryVO();
        Map<Long, DebtContactVO> byContact = new LinkedHashMap<>();

        for (GiftRecord r : records) {
            BigDecimal amount = r.getAmount() == null ? BigDecimal.ZERO : r.getAmount();
            String sub = r.getDebtSubType();
            if ("lend".equals(sub)) {
                vo.setLendSum(vo.getLendSum().add(amount));
            } else if ("collect".equals(sub)) {
                vo.setCollectSum(vo.getCollectSum().add(amount));
            } else if ("borrow".equals(sub)) {
                vo.setBorrowSum(vo.getBorrowSum().add(amount));
            } else if ("repay".equals(sub)) {
                vo.setRepaySum(vo.getRepaySum().add(amount));
            }

            if (r.getContactId() == null) {
                continue;
            }
            DebtContactVO item = byContact.computeIfAbsent(r.getContactId(), k -> {
                DebtContactVO c = new DebtContactVO();
                c.setContactId(k);
                return c;
            });
            item.setCount(item.getCount() + 1);
            item.setLastDate(r.getRecordDate());

            if ("lend".equals(sub)) {
                item.setReceivable(item.getReceivable().add(amount));
            } else if ("collect".equals(sub)) {
                item.setReceivable(item.getReceivable().subtract(amount));
            } else if ("borrow".equals(sub)) {
                item.setPayable(item.getPayable().add(amount));
            } else if ("repay".equals(sub)) {
                item.setPayable(item.getPayable().subtract(amount));
            }
        }

        List<DebtContactVO> list = new ArrayList<>(byContact.values());
        fillContactNames(list);

        int debtors = 0;
        int creditors = 0;
        for (DebtContactVO c : list) {
            c.setNet(c.getReceivable().subtract(c.getPayable()));
            vo.setReceivable(vo.getReceivable().add(c.getReceivable()));
            vo.setPayable(vo.getPayable().add(c.getPayable()));
            if (c.getNet().signum() > 0) {
                debtors++;
            } else if (c.getNet().signum() < 0) {
                creditors++;
            }
        }
        vo.setDebtorCount(debtors);
        vo.setCreditorCount(creditors);
        vo.setNet(vo.getReceivable().subtract(vo.getPayable()));

        // 余额已经结清的对象排后面，欠得多的排前面，一眼看到大数
        list.sort((a, b) -> b.getNet().abs().compareTo(a.getNet().abs()));
        vo.setContacts(list);
        return vo;
    }

    private void fillContactNames(List<DebtContactVO> list) {
        if (list.isEmpty()) {
            return;
        }
        Set<Long> ids = list.stream().map(DebtContactVO::getContactId).filter(Objects::nonNull).collect(Collectors.toSet());
        if (ids.isEmpty()) {
            return;
        }
        Map<Long, Contact> map = contactMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Contact::getId, c -> c, (a, b) -> a));
        for (DebtContactVO c : list) {
            Contact contact = map.get(c.getContactId());
            if (contact != null) {
                c.setContactName(contact.getName());
                c.setContactAddress(contact.getAddress());
            }
        }
    }
}
