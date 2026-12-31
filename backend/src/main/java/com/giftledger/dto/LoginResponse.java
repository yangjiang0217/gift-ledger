package com.giftledger.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Data;

@Data
public class LoginResponse {

    /** 只有登录接口会填；查个人资料时不返回这个字段，免得前端把它补进本地那份用户信息里留个 null */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    private String token;
    private Long userId;
    private String username;
    private String realName;
    private String role;
    private String avatar;
    /** 登录后是否必须先改密码：初始口令、管理员重置的口令为 true，前端据此直接跳到改密码页 */
    private Boolean mustChangePwd;
}
