package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.giftledger.dto.ContactStatVO;
import com.giftledger.dto.GroupStatVO;
import com.giftledger.dto.MonthStatVO;
import com.giftledger.dto.OverviewVO;
import com.giftledger.dto.YearStatVO;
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
    private static final DateTimeFormatter YEAR_FMT = DateTimeFormatter.ofPattern("yyyy");

    /** 统计只算正常记录，已作废的不进任何口径 */
    /** 人情统计只看人情往来：借还的钱不是人情收支，混进来会让“收了多少/送了多少”虚高 */
    private LambdaQueryWrapper<GiftRecord> activeRecords() {
        return new LambdaQueryWrapper<GiftRecord>()
                .eq(GiftRecord::getStatus, 1)
                .eq(GiftRecord::getRecordKind, RecordService.KIND_GIFT);
    }

    public OverviewVO overview() {
        List<GiftRecord> records = recordMapper.selectList(activeRecords());
        OverviewVO vo = new OverviewVO();
        vo.setTotalCount(records.size());
        BigDecimal in = BigDecimal.ZERO;
        BigDecimal out = BigDecimal.ZERO;
        long unknown = 0;
        for (GiftRecord r : records) {
            if (r.getAmount() == null) {
                unknown++;
            }
            BigDecimal amount = r.getAmount() == null ? BigDecimal.ZERO : r.getAmount();
            if (IN.equals(r.getDirection())) {
                in = in.add(amount);
            } else if (OUT.equals(r.getDirection())) {
                out = out.add(amount);
            }
        }
        vo.setUnknownAmountCount(unknown);
        vo.setTotalIn(in);
        vo.setTotalOut(out);
        return vo;
    }

    /**
     * 按对象汇总。对象可能上千个，默认只回往来金额最大的 limit 个，其余折叠为“其他”，
     * 避免一次返回上千行把页面拖死。ids 非空时只统计指定对象（列表页当前页用）。
     */
    public List<ContactStatVO> byContact(Integer limit, List<Long> ids) {
        LambdaQueryWrapper<GiftRecord> rqw = activeRecords();
        if (ids != null && !ids.isEmpty()) {
            rqw.in(GiftRecord::getContactId, ids);
        }
        List<GiftRecord> records = recordMapper.selectList(rqw);
        Map<Long, Contact> contactMap = contactMapper.selectList(new LambdaQueryWrapper<>()).stream()
                .collect(Collectors.toMap(Contact::getId, c -> c, (a, b) -> a));

        Map<Long, ContactStatVO> grouped = new LinkedHashMap<>();
        for (GiftRecord r : records) {
            ContactStatVO stat = grouped.computeIfAbsent(r.getContactId(), id -> {
                ContactStatVO v = new ContactStatVO();
                v.setContactId(id);
                Contact contact = contactMap.get(id);
                v.setContactName(contact == null ? "未知" : contact.getName());
                v.setContactAddress(contact == null ? "" : contact.getAddress());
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
        List<ContactStatVO> all = new ArrayList<>(grouped.values());
        if (ids != null && !ids.isEmpty()) {
            return all;
        }
        int top = limit == null ? 20 : Math.max(1, Math.min(limit, 50));
        if (all.size() <= top) {
            return all;
        }
        all.sort((a, b) -> b.getTotalIn().add(b.getTotalOut()).compareTo(a.getTotalIn().add(a.getTotalOut())));
        List<ContactStatVO> result = new ArrayList<>(all.subList(0, top));
        ContactStatVO other = new ContactStatVO();
        other.setContactId(0L);
        other.setContactName("其他对象");
        other.setContactAddress("合计 " + (all.size() - top) + " 位");
        for (ContactStatVO v : all.subList(top, all.size())) {
            other.setCount(other.getCount() + v.getCount());
            other.setTotalIn(other.getTotalIn().add(v.getTotalIn()));
            other.setTotalOut(other.getTotalOut().add(v.getTotalOut()));
        }
        result.add(other);
        return result;
    }

    /**
     * 按事由汇总。人情往来里真正关心的维度是红白喜事，事由种类有限，
     * 不会像对象一样越用越多；超出 limit 的合并成“其他事由”。
     */
    public List<GroupStatVO> byReason(Integer limit) {
        return groupBy(recordMapper.selectList(activeRecords()), true, limit);
    }

    /**
     * 按类型汇总（现金/实物/烟酒等），维度同样有限。
     */
    public List<GroupStatVO> byCategory(Integer limit) {
        return groupBy(recordMapper.selectList(activeRecords()), false, limit);
    }

    private List<GroupStatVO> groupBy(List<GiftRecord> records, boolean byReason, Integer limit) {
        Map<String, GroupStatVO> grouped = new LinkedHashMap<>();
        for (GiftRecord r : records) {
            String raw = byReason ? r.getReason() : r.getGiftCategory();
            String name = (raw == null || raw.trim().isEmpty()) ? (byReason ? "未填写事由" : "未分类") : raw.trim();
            GroupStatVO stat = grouped.computeIfAbsent(name, n -> {
                GroupStatVO v = new GroupStatVO();
                v.setName(n);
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
        List<GroupStatVO> all = new ArrayList<>(grouped.values());
        all.sort((a, b) -> b.getTotalIn().add(b.getTotalOut()).compareTo(a.getTotalIn().add(a.getTotalOut())));
        int top = limit == null ? 12 : Math.max(1, Math.min(limit, 30));
        if (all.size() <= top) {
            return all;
        }
        List<GroupStatVO> result = new ArrayList<>(all.subList(0, top));
        GroupStatVO other = new GroupStatVO();
        other.setName("其他（" + (all.size() - top) + " 项）");
        for (GroupStatVO v : all.subList(top, all.size())) {
            other.setCount(other.getCount() + v.getCount());
            other.setTotalIn(other.getTotalIn().add(v.getTotalIn()));
            other.setTotalOut(other.getTotalOut().add(v.getTotalOut()));
        }
        result.add(other);
        return result;
    }

    /**
     * 按年汇总：一年一行，跨年对比用。
     */
    public List<YearStatVO> byYear() {
        List<GiftRecord> records = recordMapper.selectList(activeRecords());
        Map<String, YearStatVO> grouped = new TreeMap<>();
        for (GiftRecord r : records) {
            if (r.getRecordDate() == null) {
                continue;
            }
            String year = r.getRecordDate().format(YEAR_FMT);
            YearStatVO stat = grouped.computeIfAbsent(year, y -> {
                YearStatVO v = new YearStatVO();
                v.setYear(y);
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
        List<GiftRecord> records = recordMapper.selectList(activeRecords());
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
