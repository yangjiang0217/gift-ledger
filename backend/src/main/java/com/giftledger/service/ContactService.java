package com.giftledger.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.BizException;
import com.giftledger.common.LikeSql;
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
    private final OpLogService opLogService;

    /**
     * 对象可能有几百上千个，列表一律分页；keyword 同时匹配姓名与地址。
     */
    public Page<Contact> page(int pageNum, int pageSize, String keyword, boolean includeDisabled) {
        LambdaQueryWrapper<Contact> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = LikeSql.escape(keyword.trim());
            qw.and(w -> w.like(Contact::getName, kw).or().like(Contact::getAddress, kw));
        }
        // 默认只看启用的；已停用的要显式要，避免误选到停用对象
        if (!includeDisabled) {
            qw.eq(Contact::getStatus, 1);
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
            String kw = LikeSql.escape(keyword.trim());
            qw.and(w -> w.like(Contact::getName, kw).or().like(Contact::getAddress, kw));
        }
        // 记账选对象时只给启用的
        qw.eq(Contact::getStatus, 1);
        qw.orderByDesc(Contact::getUpdatedAt).last("LIMIT " + Math.max(1, Math.min(limit, 50)));
        return contactMapper.selectList(qw);
    }

    public List<Contact> list(String keyword) {
        LambdaQueryWrapper<Contact> qw = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(keyword)) {
            String kw = LikeSql.escape(keyword.trim());
            qw.and(w -> w.like(Contact::getName, kw)
                    .or().like(Contact::getAddress, kw));
        }
        qw.eq(Contact::getStatus, 1);
        qw.orderByDesc(Contact::getUpdatedAt);
        return contactMapper.selectList(qw);
    }

    public Long create(Contact contact) {
        PermissionGuard.requireWritable();
        normalizeAndCheck(contact, null);
        contact.setId(null);
        contact.setStatus(1);
        contactMapper.insert(contact);
        opLogService.record(OpLogService.CONTACT_CREATE, "CONTACT", contact.getId(), describe(contact));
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
        opLogService.record(OpLogService.CONTACT_UPDATE, "CONTACT", contact.getId(), describe(contact));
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
        // 长度按表字段来：超了在库里会直接报错，用户只看到“系统繁忙”，这里提前说清楚
        checkLength(contact.getName(), 50, "对象姓名");
        checkLength(contact.getAddress(), 200, "对象地址");
        checkLength(contact.getRemark(), 500, "备注");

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
            throw new BizException("同名同地址的对象已存在，若它是已停用的，请先在对象页恢复启用");
        }
    }

    private void checkLength(String value, int max, String label) {
        if (value != null && value.length() > max) {
            throw new BizException(label + "最多 " + max + " 个字，现在有 " + value.length() + " 个");
        }
    }

    /** 日志详情：姓名（地址） */
    private String describe(Contact c) {        if (c == null) {
            return "对象未知";
        }
        return StringUtils.hasText(c.getAddress()) ? c.getName() + "（" + c.getAddress() + "）" : c.getName();
    }

    /** 按 id 取一位对象：从对象页点进往来记录时，下拉里不一定有它（对象可能上千） */
    public Contact detail(Long id) {
        Contact c = contactMapper.selectById(id);
        if (c == null) {
            throw new BizException("对象不存在");
        }
        return c;
    }

    /**
     * 对象也不物理删除：日志里引用了对象姓名与地址，删掉就悬空了。
     * 停用后不再出现在选择列表与默认列表，历史记录照常显示，可随时恢复启用。
     */
    public void changeStatus(Long id, Integer status) {
        PermissionGuard.requireWritable();
        if (status == null || (status != 0 && status != 1)) {
            throw new BizException("状态值不合法");
        }
        Contact exist = contactMapper.selectById(id);
        if (exist == null) {
            throw new BizException("对象不存在");
        }
        // 已经是这个状态就别再写库、也别再记一条日志
        if (exist.getStatus() != null && exist.getStatus().equals(status)) {
            return;
        }
        exist.setStatus(status);
        if (contactMapper.updateById(exist) == 0) {
            throw new BizException("对象刚被其他人改过，请刷新后再试");
        }
        opLogService.record(status == 0 ? OpLogService.CONTACT_DISABLE : OpLogService.CONTACT_ENABLE,
                "CONTACT", exist.getId(),
                (status == 0 ? "停用对象：" : "启用对象：") + describe(exist));
    }
}
