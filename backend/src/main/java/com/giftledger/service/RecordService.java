package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.dto.RecordExportVO;
import com.giftledger.dto.RecordQuery;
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
        qw.orderByDesc(GiftRecord::getRecordDate).orderByDesc(GiftRecord::getId);

        Page<GiftRecord> page = recordMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), qw);
        fillContactNames(page.getRecords());
        return page;
    }

    public Long create(RecordSaveRequest request) {
        CurrentUser user = PermissionGuard.requireWritable();
        // 停用的对象不允许再记账，避免新数据挂到停用对象上
        Contact contact = request.getContactId() == null ? null : contactMapper.selectById(request.getContactId());
        if (contact == null) {
            throw new BizException("往来对象不存在");
        }
        if (contact.getStatus() != null && contact.getStatus() == 0) {
            throw new BizException("该往来对象已停用，请换一个对象或先恢复启用");
        }
        GiftRecord record = new GiftRecord();
        BeanUtils.copyProperties(request, record);
        record.setId(null);
        record.setCreatorId(user.getUserId());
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
        GiftRecord record = new GiftRecord();
        BeanUtils.copyProperties(request, record);
        // 乐观锁由 MyBatis-Plus 按 version 校验
        int rows = recordMapper.updateById(record);
        if (rows == 0) {
            throw new BizException("记录已被他人修改，请刷新后重试");
        }
        opLogService.record(OpLogService.RECORD_UPDATE, "RECORD", record.getId(), describe(record));
    }

    public void delete(Long id) {
        PermissionGuard.requireWritable();
        GiftRecord exist = recordMapper.selectById(id);
        if (exist == null) {
            throw new BizException("记录不存在");
        }
        recordMapper.deleteById(id);
        opLogService.record(OpLogService.RECORD_DELETE, "RECORD", id, describe(exist));
    }

    public List<RecordExportVO> exportList(RecordQuery query) {
        LambdaQueryWrapper<GiftRecord> qw = buildWrapper(query);
        qw.orderByAsc(GiftRecord::getRecordDate);
        List<GiftRecord> records = recordMapper.selectList(qw);
        fillContactNames(records);
        List<RecordExportVO> list = new ArrayList<>();
        for (GiftRecord r : records) {
            RecordExportVO vo = new RecordExportVO();
            vo.setRecordDate(r.getRecordDate() == null ? "" : r.getRecordDate().toString());
            vo.setContactName(r.getContactName());
            vo.setContactAddress(r.getContactAddress());
            vo.setDirection(r.getDirection());
            vo.setReason(r.getReason());
            vo.setGiftCategory(r.getGiftCategory());
            vo.setAmount(r.getAmount());
            vo.setGiftContent(r.getGiftContent());
            vo.setRemark(r.getRemark());
            list.add(vo);
        }
        opLogService.record(OpLogService.RECORD_EXPORT, "RECORD", null, "导出往来记录 " + list.size() + " 条");
        return list;
    }

    /** 日志详情要能一眼看出是哪一笔：对象（地址）+ 方向·事由 + 金额或物品 */
    private String describe(GiftRecord r) {
        StringBuilder sb = new StringBuilder();
        String who = null;
        if (r.getContactId() != null) {
            Contact c = contactMapper.selectById(r.getContactId());
            if (c != null) {
                who = StringUtils.hasText(c.getAddress()) ? c.getName() + "（" + c.getAddress() + "）" : c.getName();
            }
        }
        sb.append(who == null ? "对象未知" : who);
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

    private LambdaQueryWrapper<GiftRecord> buildWrapper(RecordQuery query) {
        LambdaQueryWrapper<GiftRecord> qw = new LambdaQueryWrapper<>();
        if (query.getContactId() != null) {
            qw.eq(GiftRecord::getContactId, query.getContactId());
        }
        if (StringUtils.hasText(query.getDirection())) {
            qw.eq(GiftRecord::getDirection, query.getDirection());
        }
        if (StringUtils.hasText(query.getReason())) {
            qw.like(GiftRecord::getReason, query.getReason());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String kw = query.getKeyword().trim();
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
}
