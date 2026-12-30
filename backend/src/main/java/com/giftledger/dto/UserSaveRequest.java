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

    /** 密码不从这里传：新建账号由系统生成，改密码走「重置密码」；带了值接口会直接拒绝 */
    private String password;

    private String realName;

    @NotBlank(message = "角色不能为空")
    @Pattern(regexp = "admin|normal|viewer", message = "角色取值非法")
    private String role;
}
