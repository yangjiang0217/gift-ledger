package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.dto.ContactStatVO;
import com.giftledger.dto.MonthStatVO;
import com.giftledger.dto.OverviewVO;
import com.giftledger.entity.Contact;
import com.giftledger.entity.GiftRecord;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.mapper.GiftRecordMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class StatsService {

    private final GiftRecordMapper recordMapper;
    private final ContactMapper contactMapper;

    private static final String IN = "收到";
    private static final String OUT = "送出";
    private static final DateTimeFormatter MONTH_FMT = DateTimeFormatter.ofPattern("yyyy-MM");

    public OverviewVO overview() {
        List<GiftRecord> records = recordMapper.selectList(new LambdaQueryWrapper<>());
        OverviewVO vo = new OverviewVO();
        vo.setTotalCount(records.size());
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        for (GiftRecord r : records) {
            BigDecimal amount = r.getAmount() == null ? BigDecimal.ZERO : r.getAmount();
            if (IN.equals(r.getDirection())) {
                in = in.add(amount);
            } else if (OUT.equals(r.getDirection())) {
                out = out.add(amount);
            }
        }
        vo.setTotalIn(in);
        vo.setTotalOut(out);
        return vo;
    }

    public List<ContactStatVO> byContact() {
        List<GiftRecord> records = recordMapper.selectList(new LambdaQueryWrapper<>());
        Map<Long, Contact> contactMap = contactMapper.selectList(new LambdaQueryWrapper<>()).stream()
                .collect(Collectors.toMap(Contact::getId, c -> c, (a, b) -> a));

        Map<Long, ContactStatVO> grouped = new LinkedHashMap<>();
        for (GiftRecord r : records) {
            ContactStatVO stat = grouped.computeIfAbsent(r.getContactId(), id -> {
                ContactStatVO v = new ContactStatVO();
                v.setContactId(id);
                Contact contact = contactMap.get(id);
                v.setContactName(contact == null ? "未知" : contact.getName());
                return v;
            });
            BigDecimal amount = r.getAmount() == null ? BigDecimal.ZERO : r.getAmount();
            stat.setCount(stat.getCount() + 1);
            if (IN.equals(r.getDirection())) {
                stat.setTotalIn(stat.getTotalIn().add(amount));
            } else if (OUT.equals(r.getDirection())) {
                stat.setTotalOut(stat.getTotalOut().add(amount));
            }
        }
        return new ArrayList<>(grouped.values());
    }

    public List<MonthStatVO> byMonth() {
        List<GiftRecord> records = recordMapper.selectList(new LambdaQueryWrapper<>());
        Map<String, MonthStatVO> grouped = new TreeMap<>();
        for (GiftRecord r : records) {
            if (r.getRecordDate() == null) {
                continue;
            }
            String month = r.getRecordDate().format(MONTH_FMT);
            MonthStatVO stat = grouped.computeIfAbsent(month, m -> {
                MonthStatVO v = new MonthStatVO();
                v.setMonth(m);
                return v;
            });
            BigDecimal amount = r.getAmount() == null ? BigDecimal.ZERO : r.getAmount();
            stat.setCount(stat.getCount() + 1);
            if (IN.equals(r.getDirection())) {
                stat.setTotalIn(stat.getTotalIn().add(amount));
            } else if (OUT.equals(r.getDirection())) {
                stat.setTotalOut(stat.getTotalOut().add(amount));
            }
        }
        return new ArrayList<>(grouped.values());
    }
}
