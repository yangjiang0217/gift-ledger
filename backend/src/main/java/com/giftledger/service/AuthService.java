package com.giftledger.service;

import com.giftledger.dto.LoginRequest;
import com.giftledger.dto.LoginResponse;

public interface AuthService {

    LoginResponse login(LoginRequest request);

    /** 当前登录人的最新资料（不含 token），用于前端刷新姓名与头像 */
    LoginResponse profile();
}
