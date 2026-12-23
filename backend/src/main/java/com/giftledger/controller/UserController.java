package com.giftledger.controller;

import com.giftledger.common.Result;
import com.giftledger.dto.UserSaveRequest;
import com.giftledger.entity.SysUser;
import com.giftledger.service.SysUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final SysUserService sysUserService;

    @GetMapping
    public Result<List<SysUser>> list() {
        return Result.ok(sysUserService.list());
    }

    @PostMapping
    public Result<Void> create(@Valid @RequestBody UserSaveRequest req) {
        sysUserService.create(req);
        return Result.ok();
    }

    @PutMapping
    public Result<Void> update(@Valid @RequestBody UserSaveRequest req) {
        sysUserService.update(req);
        return Result.ok();
    }

    @DeleteMapping("/{id}")
    public Result<Void> delete(@PathVariable Long id) {
        sysUserService.delete(id);
        return Result.ok();
    }
}
