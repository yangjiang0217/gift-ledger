package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.entity.Contact;
import com.giftledger.mapper.ContactMapper;
import com.giftledger.security.PermissionGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ContactService {

    private final ContactMapper contactMapper;

    /**
     * 对象可能有几百上千个，列表一律分页；keyword 同时匹配姓名与地址。
     */
    public Page<Contact> page(int pageNum, int pageSize, String keyword) {
        LambdaQueryWrapper<Contact> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            qw.and(w -> w.like(Contact::getName, kw).or().like(Contact::getAddress, kw));
        }
        qw.orderByDesc(Contact::getUpdatedAt).orderByDesc(Contact::getId);
        return contactMapper.selectPage(new Page<>(pageNum, pageSize), qw);
    }

    /**
     * 下拉选择的远程检索：只回前 limit 条，避免一次性把上千个对象推给前端。
     */
    public List<Contact> options(String keyword, int limit) {
        LambdaQueryWrapper<Contact> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            qw.and(w -> w.like(Contact::getName, kw).or().like(Contact::getAddress, kw));
        }
        qw.orderByDesc(Contact::getUpdatedAt).last("LIMIT " + Math.max(1, Math.min(limit, 50)));
        return contactMapper.selectList(qw);
    }

    public List<Contact> list(String keyword) {
        LambdaQueryWrapper<Contact> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(Contact::getName, keyword)
                    .or().like(Contact::getAddress, keyword));
        }
        qw.orderByDesc(Contact::getUpdatedAt);
        return contactMapper.selectList(qw);
    }

    public Long create(Contact contact) {
        PermissionGuard.requireWritable();
        normalizeAndCheck(contact, null);
        contact.setId(null);
        contactMapper.insert(contact);
        return contact.getId();
    }

    public void update(Contact contact) {
        PermissionGuard.requireWritable();
        if (contact.getId() == null) {
            throw new BizException("缺少联系人ID");
        }
        normalizeAndCheck(contact, contact.getId());
        if (contactMapper.updateById(contact) == 0) {
            throw new BizException("联系人不存在");
        }
    }

    /**
     * 姓名会重名，对象靠「姓名 + 地址」唯一确定：
     * 1) 地址统一存空串，不留 null，避免唯一索引失效；
     * 2) 已经存在同名对象时，本次必须填写地址，否则无法区分；
     * 3) 同名且同地址视为同一个人，拒绝重复建档。
     */
    private void normalizeAndCheck(Contact contact, Long selfId) {
        contact.setName(contact.getName() == null ? null : contact.getName().trim());
        contact.setAddress(contact.getAddress() == null ? "" : contact.getAddress().trim());
        if (!StringUtils.hasText(contact.getName())) {
            throw new BizException("对象姓名不能为空");
        }

        LambdaQueryWrapper<Contact> qw = new LambdaQueryWrapper<Contact>()
                .eq(Contact::getName, contact.getName());
        if (selfId != null) {
            qw.ne(Contact::getId, selfId);
        }
        List<Contact> sameName = contactMapper.selectList(qw);

        if (sameName.isEmpty()) {
            return;
        }
        if (!StringUtils.hasText(contact.getAddress())) {
            throw new BizException("已有同名对象，请填写地址用于区分");
        }
        boolean duplicated = sameName.stream()
                .anyMatch(c -> contact.getAddress().equals(c.getAddress()));
        if (duplicated) {
            throw new BizException("同名同地址的对象已存在，请直接使用已有对象");
        }
    }

    public void delete(Long id) {
        PermissionGuard.requireWritable();
        Contact exist = contactMapper.selectById(id);
        if (exist == null) {
            throw new BizException("联系人不存在");
        }
        try {
            contactMapper.deleteById(id);
        } catch (Exception e) {
            throw new BizException("该联系人下仍有关联记录，无法删除");
        }
    }
}
