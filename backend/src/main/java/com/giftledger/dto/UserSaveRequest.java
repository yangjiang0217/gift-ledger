package com.giftledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class UserSaveRequest {

    /** 编辑时必填 */
    private Long id;

    @NotBlank(message = "账号不能为空")
    private String username;

    /** 新增时必填；编辑时留空表示不修改密码 */
    private String password;

    private String realName;

    @NotBlank(message = "角色不能为空")
    @Pattern(regexp = "admin|normal|viewer", message = "角色取值非法")
    private String role;
}
