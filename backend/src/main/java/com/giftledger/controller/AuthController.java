package com.giftledger.controller;

import com.giftledger.common.Result;
import com.giftledger.dto.LoginRequest;
import com.giftledger.dto.LoginResponse;
import com.giftledger.security.CurrentUser;
import com.giftledger.security.UserContext;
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
    public Result<CurrentUser> me() {
        return Result.ok(UserContext.get());
    }
}
