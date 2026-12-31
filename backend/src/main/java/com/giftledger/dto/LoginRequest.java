package com.giftledger.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class LoginRequest {

    @NotBlank(message = "账号不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;

    /**
     * 设备标识：前端 localStorage 里的随机 UUID，由请求头 X-Device-Id 传进来。
     * 用来在同一出口 IP 下区分不同设备，只做限速计数，不参与鉴权。
     */
    private String deviceId;
}
