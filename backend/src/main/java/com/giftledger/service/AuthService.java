package com.giftledger.service;

import com.giftledger.dto.LoginRequest;
import com.giftledger.dto.LoginResponse;

public interface AuthService {

    LoginResponse login(LoginRequest request);
}
