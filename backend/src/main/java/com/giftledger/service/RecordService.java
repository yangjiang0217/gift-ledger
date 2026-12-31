package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.common.LikeSql;
import com.giftledger.dto.RecordExportVO;
import com.giftledger.dto.RecordQuery;
import com.giftledger.dto.RangeCheckVO;
import com.giftledger.dto.RecordSaveRequest;
import com.giftledger.entity.Contact;
import com.giftledger.entity.GiftRecord;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.mapper.GiftRecordMapper;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.PermissionGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RecordService {

    private final GiftRecordMapper recordMapper;
    private final ContactMapper contactMapper;
    private final OpLogService opLogService;

    public Page<GiftRecord> page(RecordQuery query) {
        LambdaQueryWrapper<GiftRecord> qw = buildWrapper(query);
        // 已作废的默认不出现，需要时显式带上
        if (query.getIncludeVoided() == null || !query.getIncludeVoided()) {
            qw.eq(GiftRecord::getStatus, 1);
        }
        qw.orderByDesc(GiftRecord::getRecordDate).orderByDesc(GiftRecord::getId);

        Page<GiftRecord> page = recordMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), qw);
        fillContactNames(page.getRecords());
        return page;
    }

    public Long create(RecordSaveRequest request) {
        CurrentUser user = PermissionGuard.requireWritable();
        // 停用的对象不允许再记账，避免新数据挂到停用对象上
        requireUsableContact(request.getContactId());
        GiftRecord record = new GiftRecord();
        BeanUtils.copyProperties(request, record);
        record.setId(null);
        normalizeKind(record);
        record.setCreatorId(user.getUserId());
        record.setStatus(1);
        record.setVersion(0);
        recordMapper.insert(record);
        opLogService.record(OpLogService.RECORD_CREATE, "RECORD", record.getId(), describe(record));
        return record.getId();
    }

    public void update(RecordSaveRequest request) {
        PermissionGuard.requireWritable();
        if (request.getId() == null) {
            throw new BizException("缺少记录ID");
        }
        GiftRecord exist = recordMapper.selectById(request.getId());
        if (exist == null) {
            throw new BizException("记录不存在");
        }
        if (exist.getStatus() != null && exist.getStatus() == 0) {
            throw new BizException("这条记录已作废，恢复后才能修改");
        }
        // 版本号必须带上：漏传就等于绕过乐观锁，两个人同时改会互相覆盖
        if (request.getVersion() == null) {
            throw new BizException("缺少版本号，请刷新页面后重试");
        }
        // 沿用原对象时不受对象停用影响：这条记录本来就挂在它下面，改金额备注属于历史修正；
        // 只有换成另一个对象才要求新对象是启用的
        Contact target = request.getContactId() == null ? null : contactMapper.selectById(request.getContactId());
        if (target == null) {
            throw new BizException("往来对象不存在");
        }
        if (!Objects.equals(request.getContactId(), exist.getContactId())
                && target.getStatus() != null && target.getStatus() == 0) {
            throw new BizException("该往来对象已停用，请换一个对象或先恢复启用");
        }
        // 人情与借还建好就定死：两种类型的字段口径完全不同，互转只会互相带脏数据
        String existKind = StringUtils.hasText(exist.getRecordKind()) ? exist.getRecordKind() : KIND_GIFT;
        if (StringUtils.hasText(request.getRecordKind()) && !existKind.equals(request.getRecordKind())) {
            throw new BizException("记录类型不能改，这一笔是"
                    + (KIND_DEBT.equals(existKind) ? "借还" : "人情") + "；记错了请作废这一笔再重新记");
        }
        GiftRecord record = new GiftRecord();
        BeanUtils.copyProperties(request, record);
        record.setRecordKind(existKind);
        normalizeKind(record);
        // 没有任何字段变化就直接返回：不写库（版本号、更新时间都不动），也不留一条「改了但没变」的日志
        if (noFieldChanged(exist, record)) {
            return;
        }
        // 乐观锁由 MyBatis-Plus 按 version 校验
        int rows = recordMapper.updateById(record);
        if (rows == 0) {
            throw new BizException("记录已被他人修改，请刷新后重试");
        }
        GiftRecord after = recordMapper.selectById(record.getId());
        if (after == null) {
            return;
        }
        List<String> changes = recordChanges(exist, after);
        if (changes.isEmpty()) {
            return;
        }
        opLogService.record(OpLogService.RECORD_UPDATE, "RECORD", record.getId(),
                describeUpdate(exist, changes));
    }

    /**
     * 请求里带了的字段是否全都与库里一致。请求里没带的字段（null）不参与比较——
     * updateById 本来就跳过 null，拿它比会误判成「有改动」。
     */
    private boolean noFieldChanged(GiftRecord before, GiftRecord req) {
        return sameIfPresent(req.getContactId(), before.getContactId())
                && sameIfPresent(req.getRecordDate(), before.getRecordDate())
                && sameIfPresent(req.getDebtSubType(), before.getDebtSubType())
                && sameIfPresent(req.getDirection(), before.getDirection())
                && sameIfPresent(req.getReason(), before.getReason())
                && sameIfPresent(req.getGiftCategory(), before.getGiftCategory())
                && sameAmountIfPresent(req.getAmount(), before.getAmount())
                && sameIfPresent(req.getGiftContent(), before.getGiftContent())
                && sameIfPresent(req.getRemark(), before.getRemark());
    }

    private boolean sameIfPresent(Object wanted, Object current) {
        return wanted == null || Objects.equals(wanted, current);
    }

    private boolean sameAmountIfPresent(BigDecimal wanted, BigDecimal current) {
        return wanted == null || sameAmount(wanted, current);
    }

    /** 新增记账只许挂到存在且未停用的对象上 */
    private void requireUsableContact(Long contactId) {
        Contact contact = contactId == null ? null : contactMapper.selectById(contactId);
        if (contact == null) {
            throw new BizException("往来对象不存在");
        }
        if (contact.getStatus() != null && contact.getStatus() == 0) {
            throw new BizException("该往来对象已停用，请换一个对象或先恢复启用");
        }
    }

    /**
     * 记录也不物理删除：日志里引用了这一笔的对象、事由与金额，删掉就悬空。
     * 作废后不计入统计与导出，列表里默认看不到，随时可以恢复。
     */
    public void changeStatus(Long id, Integer status) {
        PermissionGuard.requireWritable();
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态值不合法");
        }
        GiftRecord exist = recordMapper.selectById(id);
        if (exist == null) {
            throw new BizException("记录不存在");
        }
        if (exist.getStatus() != null && exist.getStatus().equals(status)) {
            return;
        }
        exist.setStatus(status);
        if (recordMapper.updateById(exist) == 0) {
            throw new BizException("记录刚被其他人改过，请刷新后再试");
        }
        opLogService.record(status == 0 ? OpLogService.RECORD_VOID : OpLogService.RECORD_RESTORE,
                "RECORD", exist.getId(),
                (status == 0 ? "作废往来：" : "恢复往来：") + describe(exist));
    }

    /**
     * 条目区间统计：拿着纸本核对时，纸上是“这一页第 12 到第 25 条”，
     * 所以这里按发生日期正序编号（同日按 id 正序），取第 startNo 到 endNo 条汇总。
     */
    public RangeCheckVO rangeCheck(RecordQuery query, Integer startNo, Integer endNo) {
        LambdaQueryWrapper<GiftRecord> qw = buildWrapper(query);
        // 作废的账不进核对，纸本上也不会记废账
        qw.eq(GiftRecord::getStatus, 1);
        qw.orderByAsc(GiftRecord::getRecordDate).orderByAsc(GiftRecord::getId);
        List<GiftRecord> all = recordMapper.selectList(qw);

        RangeCheckVO vo = new RangeCheckVO();
        vo.setTotalNo((long) all.size());
        if (all.isEmpty()) {
            vo.setStartNo(1);
            vo.setEndNo(0);
            vo.setCount(0);
            vo.setInCount(0);
            vo.setOutCount(0);
            vo.setUnknownCount(0);
            return vo;
        }

        // 把起止裁剪到 1..size，用户填 0 或超出上限都不会报错
        int from = startNo == null ? 1 : Math.max(1, startNo);
        // 序号超过总数时退回最后一条，避免 subList 越界
        from = Math.min(from, all.size());
        int to = endNo == null ? Math.min(all.size(), from + 19) : Math.min(all.size(), endNo);
        if (to < from) {
            to = from;
        }
        vo.setStartNo(from);
        vo.setEndNo(to);

        List<GiftRecord> slice = new ArrayList<>(all.subList(from - 1, to));
        fillContactNames(slice);
        vo.setRecords(slice);

        int inCount = 0;
        int outCount = 0;
        int unknown = 0;
        BigDecimal inSum = BigDecimal.ZERO;
        BigDecimal outSum = BigDecimal.ZERO;
        for (GiftRecord r : slice) {
            BigDecimal amount = r.getAmount() == null ? BigDecimal.ZERO : r.getAmount();
            if (r.getAmount() == null) {
                unknown++;
            }
            if ("收到".equals(r.getDirection())) {
                inCount++;
                inSum = inSum.add(amount);
            } else if ("送出".equals(r.getDirection())) {
                outCount++;
                outSum = outSum.add(amount);
            }
        }
        vo.setCount(slice.size());
        vo.setInCount(inCount);
        vo.setInSum(inSum);
        vo.setOutCount(outCount);
        vo.setOutSum(outSum);
        vo.setUnknownCount(unknown);
        return vo;
    }

    public List<RecordExportVO> exportList(RecordQuery query) {
        LambdaQueryWrapper<GiftRecord> qw = buildWrapper(query);
        // 作废的账不进导出文件，免得导出去又被人当真
        qw.eq(GiftRecord::getStatus, 1);
        qw.orderByAsc(GiftRecord::getRecordDate);
        List<GiftRecord> records = recordMapper.selectList(qw);
        fillContactNames(records);
        List<RecordExportVO> list = new ArrayList<>();
        for (GiftRecord r : records) {
            RecordExportVO vo = new RecordExportVO();
            vo.setRecordDate(r.getRecordDate() == null ? "" : r.getRecordDate().toString());
            vo.setContactName(r.getContactName());
            vo.setContactAddress(r.getContactAddress());
            vo.setRecordKind(KIND_DEBT.equals(r.getRecordKind()) ? "借还" : "人情");
            vo.setDebtSubType(KIND_DEBT.equals(r.getRecordKind()) ? debtLabel(r.getDebtSubType()) : "");
            vo.setDirection(r.getDirection());
            vo.setReason(r.getReason());
            vo.setGiftCategory(r.getGiftCategory());
            vo.setAmount(r.getAmount());
            vo.setGiftContent(r.getGiftContent());
            vo.setRemark(r.getRemark());
            list.add(vo);
        }
        String kindText = KIND_DEBT.equals(query.getRecordKind()) ? "借还" : (KIND_GIFT.equals(query.getRecordKind()) ? "人情" : "往来");
        opLogService.record(OpLogService.RECORD_EXPORT, "RECORD", null, "导出" + kindText + "记录 " + list.size() + " 条");
        return list;
    }

    /** 人情要方向、借还不要方向；两类字段各自清空，免得脏数据混进统计 */
    private void normalizeKind(GiftRecord record) {
        // 日期必须有：库里 record_date 不能为空，漏传时不该让用户看到"系统繁忙"
        if (record.getRecordDate() == null) {
            throw new BizException("请选择日期");
        }
        // 金额只能是非负数：收还是送已经由方向表达，负数会把小计、净额和余额算歪（导入 Excel 里手写负数也在这里拦）
        if (record.getAmount() != null) {
            if (record.getAmount().signum() < 0) {
                throw new BizException("金额不能是负数");
            }
            // 统一按分四舍五入，早于入库定调；小到不足一分的不落成 0 元账
            BigDecimal amount = record.getAmount().setScale(2, RoundingMode.HALF_UP);
            if (amount.signum() == 0 && record.getAmount().signum() > 0) {
                throw new BizException("金额太小，最少 0.01 元");
            }
            // 库里是 decimal(12,2)，再大就写不进去，直接报 500 系统繁忙，这里先拦成能看懂的提示
            if (amount.compareTo(MAX_AMOUNT) > 0) {
                throw new BizException("金额太大，单笔最多 9999999999.99 元；真有这么大的一笔请拆成多条");
            }
            record.setAmount(amount);
        }
        String kind = StringUtils.hasText(record.getRecordKind()) ? record.getRecordKind() : KIND_GIFT;
        // 只认人情/借还两种内部码：前端拼错或传别的值时不能静默记成人情
        if (!KIND_GIFT.equals(kind) && !KIND_DEBT.equals(kind)) {
            throw new BizException("记录类型只能是人情往来或借还");
        }
        if (KIND_DEBT.equals(kind)) {
            if (!DEBT_SUB_TYPES.contains(record.getDebtSubType())) {
                throw new BizException("请选择借还类型");
            }
            if (record.getAmount() == null) {
                throw new BizException("借还记录要填金额");
            }
            record.setRecordKind(KIND_DEBT);
            // 借还没有“收到/送出”，方向留空，统计按子类型算
            record.setDirection(null);
            record.setGiftCategory(null);
            record.setReason(null);
            record.setGiftContent(null);
        } else {
            if (!"收到".equals(record.getDirection()) && !"送出".equals(record.getDirection())) {
                throw new BizException("请选择方向（收到/送出）");
            }
            record.setRecordKind(KIND_GIFT);
            record.setDebtSubType(null);
        }
        // 长度按表字段来：超了库里会直接报错、用户只看到“系统繁忙”，这里提前说清楚
        checkLength(record.getReason(), 50, "事由");
        checkLength(record.getGiftCategory(), 20, "礼品类型");
        checkLength(record.getGiftContent(), 200, "明细");
        checkLength(record.getRemark(), 500, "备注");
    }

    private void checkLength(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw new BizException(label + "最多 " + max + " 个字，现在有 " + value.length() + " 个");
        }
    }

    /** 日志详情要能一眼看出是哪一笔：记录编号 + 对象（地址）+ 方向·事由 + 金额或物品 */
    private String describe(GiftRecord r) {
        StringBuilder sb = new StringBuilder();
        // 记录编号与对象编号都不变，名字和金额变了也一直能对上同一笔
        if (r.getId() != null) {
            sb.append("记录#").append(r.getId()).append(" ");
        }
        sb.append(contactLabel(r.getContactId()));
        if (KIND_DEBT.equals(r.getRecordKind())) {
            sb.append(" ").append(debtLabel(r.getDebtSubType()));
        }
        if (StringUtils.hasText(r.getDirection())) {
            sb.append(" ").append(r.getDirection());
        }
        if (StringUtils.hasText(r.getReason())) {
            sb.append("·").append(r.getReason());
        }
        if (r.getAmount() != null) {
            sb.append(" ¥").append(r.getAmount().stripTrailingZeros().toPlainString());
        } else if (StringUtils.hasText(r.getGiftContent())) {
            sb.append(" ").append(r.getGiftContent());
        }
        if (r.getRecordDate() != null) {
            sb.append("（").append(r.getRecordDate()).append("）");
        }
        return sb.toString();
    }

    /**
     * 修改日志：抬头是「记录编号 + 对象编号（当时姓名地址）+ 原发生日期」，
     * 后面逐项列真正动过的字段「旧 → 新」，一项都没动也如实说明。
     */
    /**
     * 修改日志：抬头是「记录编号 + 对象编号（当时姓名地址）+ 原发生日期」，
     * 后面逐项列真正动过的字段「旧 → 新」。
     */
    private String describeUpdate(GiftRecord before, List<String> changes) {
        // 抬头取修改前的对象与日期：日期改没改，明细里会写「日期 旧 → 新」
        String head = "记录#" + (before.getId() == null ? "?" : before.getId()) + " "
                + contactLabel(before.getContactId()) + " " + textOf(before.getRecordDate());
        return head + " 修改：" + String.join("；", changes);
    }

    /** 真正变了的字段清单；空表示这次保存什么都没改（调用方据此既不写库也不记日志） */
    private List<String> recordChanges(GiftRecord before, GiftRecord after) {
        List<String> changes = new ArrayList<>();
        if (!Objects.equals(before.getContactId(), after.getContactId())) {
            changes.add("对象 " + contactLabel(before.getContactId()) + " → " + contactLabel(after.getContactId()));
        }
        if (!Objects.equals(before.getRecordDate(), after.getRecordDate())) {
            changes.add("日期 " + textOf(before.getRecordDate()) + " → " + textOf(after.getRecordDate()));
        }
        if (KIND_DEBT.equals(after.getRecordKind())
                && !Objects.equals(before.getDebtSubType(), after.getDebtSubType())) {
            changes.add("借还类型 " + debtLabel(before.getDebtSubType()) + " → " + debtLabel(after.getDebtSubType()));
        }
        if (!Objects.equals(before.getDirection(), after.getDirection())) {
            changes.add("方向 " + textOf(before.getDirection()) + " → " + textOf(after.getDirection()));
        }
        if (!Objects.equals(before.getReason(), after.getReason())) {
            changes.add("事由 " + textOf(before.getReason()) + " → " + textOf(after.getReason()));
        }
        if (!Objects.equals(before.getGiftCategory(), after.getGiftCategory())) {
            changes.add("礼品类型 " + textOf(before.getGiftCategory()) + " → " + textOf(after.getGiftCategory()));
        }
        if (!sameAmount(before.getAmount(), after.getAmount())) {
            changes.add("金额 " + moneyOf(before.getAmount()) + " → " + moneyOf(after.getAmount()));
        }
        if (!Objects.equals(before.getGiftContent(), after.getGiftContent())) {
            changes.add("明细 " + textOf(before.getGiftContent()) + " → " + textOf(after.getGiftContent()));
        }
        if (!Objects.equals(before.getRemark(), after.getRemark())) {
            changes.add("备注 " + textOf(before.getRemark()) + " → " + textOf(after.getRemark()));
        }
        return changes;
    }

    /** 日志里写对象：以不变的对象编号为准，后面带上姓名与地址，日期改了名字也对得上 */
    private String contactLabel(Long contactId) {
        if (contactId == null) {
            return "未指定";
        }
        Contact c = contactMapper.selectById(contactId);
        if (c == null) {
            return "对象#" + contactId + "（已不存在）";
        }
        String who = StringUtils.hasText(c.getAddress()) ? c.getName() + "（" + c.getAddress() + "）" : c.getName();
        return "对象#" + contactId + " " + who;
    }

    /** 日志里的字段值：空值统一写（空），别留一个看不出是空还是没写的破折号 */
    private String textOf(Object value) {
        if (value == null) {
            return "（空）";
        }
        String s = String.valueOf(value).trim();
        return s.isEmpty() ? "（空）" : s;
    }

    private String moneyOf(BigDecimal amount) {
        return amount == null ? "（空）" : "¥" + amount.stripTrailingZeros().toPlainString();
    }

    /** 金额按数值比，200 和 200.00 算没变 */
    private boolean sameAmount(BigDecimal a, BigDecimal b) {
        if (a == null && b == null) {
            return true;
        }
        if (a == null || b == null) {
            return false;
        }
        return a.compareTo(b) == 0;
    }

    private LambdaQueryWrapper<GiftRecord> buildWrapper(RecordQuery query) {
        LambdaQueryWrapper<GiftRecord> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getRecordKind())) {
            qw.eq(GiftRecord::getRecordKind, query.getRecordKind());
        }
        if (StringUtils.hasText(query.getDebtSubType())) {
            qw.eq(GiftRecord::getDebtSubType, query.getDebtSubType());
        }
        if (query.getContactId() != null) {
            qw.eq(GiftRecord::getContactId, query.getContactId());
        }
        if (StringUtils.hasText(query.getDirection())) {
            qw.eq(GiftRecord::getDirection, query.getDirection());
        }
        if (StringUtils.hasText(query.getReason())) {
            qw.like(GiftRecord::getReason, LikeSql.escape(query.getReason()));
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = LikeSql.escape(query.getKeyword().trim());
            // 对象姓名/地址也可能重名，先查出匹配的对象，再与记录字段一起做 OR
            List<Long> contactIds = contactMapper.selectList(new LambdaQueryWrapper<Contact>()
                            .and(w -> w.like(Contact::getName, kw).or().like(Contact::getAddress, kw)))
                    .stream().map(Contact::getId).collect(Collectors.toList());
            qw.and(w -> {
                w.like(GiftRecord::getReason, kw)
                        .or().like(GiftRecord::getGiftContent, kw)
                        .or().like(GiftRecord::getRemark, kw);
                if (!contactIds.isEmpty()) {
                    w.or().in(GiftRecord::getContactId, contactIds);
                }
            });
        }
        if (query.getStartDate() != null) {
            qw.ge(GiftRecord::getRecordDate, query.getStartDate());
        }
        if (query.getEndDate() != null) {
            qw.le(GiftRecord::getRecordDate, query.getEndDate());
        }
        return qw;
    }

    private void fillContactNames(List<GiftRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        Set<Long> contactIds = records.stream()
                .map(GiftRecord::getContactId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (contactIds.isEmpty()) {
            return;
        }
        Map<Long, Contact> contactMap = contactMapper.selectBatchIds(contactIds).stream()
                .collect(Collectors.toMap(Contact::getId, c -> c, (a, b) -> a));
        records.forEach(r -> {
            Contact c = contactMap.get(r.getContactId());
            if (c != null) {
                r.setContactName(c.getName());
                r.setContactAddress(c.getAddress());
            }
        });
    }

    public static final String KIND_GIFT = "gift";
    public static final String KIND_DEBT = "debt";
    private static final List<String> DEBT_SUB_TYPES = Arrays.asList("lend", "collect", "borrow", "repay");
    /** 金额列是 decimal(12,2)，超出这个数就是写不进去，提前拦成业务提示 */
    private static final BigDecimal MAX_AMOUNT = new BigDecimal("9999999999.99");

    public static String debtLabel(String subType) {
        if (subType == null) {
            return "借还";
        }
        switch (subType) {
            case "lend":
                return "借出";
            case "collect":
                return "收回";
            case "borrow":
                return "借入";
            case "repay":
                return "偿还";
            default:
                return "借还";
        }
    }
}
