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

    public Page<GiftRecord> page(RecordQuery query) {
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
            qw.and(w -> w.like(GiftRecord::getReason, query.getKeyword())
                    .or().like(GiftRecord::getGiftContent, query.getKeyword())
                    .or().like(GiftRecord::getRemark, query.getKeyword()));
        }
        if (query.getStartDate() != null) {
            qw.ge(GiftRecord::getRecordDate, query.getStartDate());
        }
        if (query.getEndDate() != null) {
            qw.le(GiftRecord::getRecordDate, query.getEndDate());
        }
        qw.orderByDesc(GiftRecord::getRecordDate).orderByDesc(GiftRecord::getId);

        Page<GiftRecord> page = recordMapper.selectPage(new Page<>(query.getPageNum(), query.getPageSize()), qw);
        fillContactNames(page.getRecords());
        return page;
    }

    public Long create(RecordSaveRequest request) {
        CurrentUser user = PermissionGuard.requireWritable();
        GiftRecord record = new GiftRecord();
        BeanUtils.copyProperties(request, record);
        record.setId(null);
        record.setCreatorId(user.getUserId());
        record.setVersion(0);
        recordMapper.insert(record);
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
    }

    public void delete(Long id) {
        PermissionGuard.requireWritable();
        GiftRecord exist = recordMapper.selectById(id);
        if (exist == null) {
            throw new BizException("记录不存在");
        }
        recordMapper.deleteById(id);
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
            vo.setDirection(r.getDirection());
            vo.setReason(r.getReason());
            vo.setGiftCategory(r.getGiftCategory());
            vo.setAmount(r.getAmount());
            vo.setGiftContent(r.getGiftContent());
            vo.setRemark(r.getRemark());
            list.add(vo);
        }
        return list;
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
            qw.and(w -> w.like(GiftRecord::getReason, query.getKeyword())
                    .or().like(GiftRecord::getGiftContent, query.getKeyword())
                    .or().like(GiftRecord::getRemark, query.getKeyword()));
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
        Map<Long, String> nameMap = contactMapper.selectBatchIds(contactIds).stream()
                .collect(Collectors.toMap(Contact::getId, Contact::getName, (a, b) -> a));
        records.forEach(r -> r.setContactName(nameMap.get(r.getContactId())));
    }
}
