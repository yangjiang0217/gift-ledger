package com.giftledger.controller;

import com.giftledger.common.Result;
import com.giftledger.dto.LoginRequest;
import com.giftledger.dto.LoginResponse;
import com.giftledger.service.AuthService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public Result<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return Result.ok(authService.login(request));
    }

    @GetMapping("/me")
    public Result<LoginResponse> me() {
        return Result.ok(authService.profile());
    }

    /**
     * 保活：页面开着但人没操作时，由前端定时调用，只顺延 10 分钟的短窗口。
     * 长窗口（4 小时）只有真实业务操作才会顺延，所以这个接口不能拿来无限续命。
     */
    @GetMapping("/keepalive")
    public Result<Void> keepalive() {
        return Result.ok();
    }
}
