package com.giftledger.controller;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.giftledger.common.Result;
import com.giftledger.entity.Contact;
import com.giftledger.service.ContactService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/contacts")
@RequiredArgsConstructor
public class ContactController {

    private final ContactService contactService;

    /** 对象列表：分页返回，keyword 同时匹配姓名与地址 */
    @GetMapping
    public Result<Page<Contact>> page(
            @RequestParam(defaultValue = "1") int pageNum,
            @RequestParam(defaultValue = "20") int pageSize,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "false") boolean includeDisabled) {
        int size = Math.max(1, Math.min(pageSize, 100));
        return Result.ok(contactService.page(Math.max(1, pageNum), size, keyword, includeDisabled));
    }

    /** 下拉远程检索：只回前若干条，供记录页选择往来对象 */
    @GetMapping("/options")
    public Result<List<Contact>> options(
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "20") int limit) {
        return Result.ok(contactService.options(keyword, limit));
    }

    /** 按 id 取一位对象：对象页点进往来记录后，记录页用它把对象名补进筛选框 */
    @GetMapping("/{id}")
    public Result<Contact> detail(@PathVariable Long id) {
        return Result.ok(contactService.detail(id));
    }

    /** 兼容旧调用：仍返回全部对象，仅用于导出等小数据场景 */
    @GetMapping("/all")
    public Result<List<Contact>> all(@RequestParam(required = false) String keyword) {
        return Result.ok(contactService.list(keyword));
    }

    @PostMapping
    public Result<Long> create(@RequestBody Contact contact) {
        return Result.ok(contactService.create(contact));
    }

    @PutMapping
    public Result<Void> update(@RequestBody Contact contact) {
        contactService.update(contact);
        return Result.ok();
    }

    /** 对象不删除，只停用/启用：DELETE 接口已下线，停用后历史记录照常显示 */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        contactService.changeStatus(id, status);
        return Result.ok();
    }
}
