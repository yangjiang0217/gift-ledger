package com.giftledger.controller;

import com.giftledger.common.Result;
import com.giftledger.dto.ChangePasswordRequest;
import com.giftledger.dto.ProfileUpdateRequest;
import com.giftledger.dto.UserSaveRequest;
import com.giftledger.dto.UserVO;
import com.giftledger.service.SysUserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final SysUserService sysUserService;

    @GetMapping
    public Result<List<UserVO>> list() {
        // 只返回界面要用的字段，密码哈希、密码版本号一律不外发
        return Result.ok(sysUserService.list().stream().map(UserVO::of).toList());
    }

    /** 新建账号：密码由系统随机生成，明文只回这一次，由管理员转告本人 */
    @PostMapping
    public Result<String> create(@Valid @RequestBody UserSaveRequest req) {
        return Result.ok(sysUserService.create(req));
    }

    @PutMapping
    public Result<Void> update(@Valid @RequestBody UserSaveRequest req) {
        sysUserService.update(req);
        return Result.ok();
    }

    /** 自己改个人信息（姓名、头像），任何登录用户都能改自己的 */
    @PutMapping("/me/profile")
    public Result<UserVO> updateProfile(@Valid @RequestBody ProfileUpdateRequest req) {
        return Result.ok(UserVO.of(sysUserService.updateProfile(req)));
    }

    /** 自己改密码，需要原密码；改完旧 token 全部作废，返回一个换发的新 token 给当前会话用 */
    @PutMapping("/me/password")
    public Result<Map<String, String>> changePassword(@Valid @RequestBody ChangePasswordRequest req) {
        return Result.ok(Map.of("token", sysUserService.changeOwnPassword(req)));
    }

    /** 管理员重置密码：系统随机生成，明文只回这一次，由管理员转告本人 */
    @PostMapping("/{id}/reset-password")
    public Result<String> resetPassword(@PathVariable Long id) {
        return Result.ok(sysUserService.resetPassword(id));
    }

    /** 用户只停用、不删除：status 传 0 停用，传 1 恢复启用 */
    @PutMapping("/{id}/status")
    public Result<Void> changeStatus(@PathVariable Long id, @RequestParam Integer status) {
        sysUserService.changeStatus(id, status);
        return Result.ok();
    }
}
