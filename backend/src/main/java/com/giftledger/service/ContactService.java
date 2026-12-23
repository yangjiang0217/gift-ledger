package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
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

    public List<Contact> list(String keyword) {
        LambdaQueryWrapper<Contact> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            qw.and(w -> w.like(Contact::getName, keyword)
                    .or().like(Contact::getPhone, keyword));
        }
        qw.orderByDesc(Contact::getUpdatedAt);
        return contactMapper.selectList(qw);
    }

    public Long create(Contact contact) {
        PermissionGuard.requireWritable();
        if (!StringUtils.hasText(contact.getName())) {
            throw new BizException("联系人姓名不能为空");
        }
        contact.setId(null);
        contactMapper.insert(contact);
        return contact.getId();
    }

    public void update(Contact contact) {
        PermissionGuard.requireWritable();
        if (contact.getId() == null) {
            throw new BizException("缺少联系人ID");
        }
        if (contactMapper.updateById(contact) == 0) {
            throw new BizException("联系人不存在");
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
