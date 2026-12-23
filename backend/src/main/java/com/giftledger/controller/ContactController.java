package com.giftledger.controller;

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

    @GetMapping
    public Result<List<Contact>> list(@RequestParam(required = false) String keyword) {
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

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        contactService.delete(id);
        return Result.ok();
    }
}
