package com.giftledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 自己修改密码：要验原密码
 */
@Data
public class ChangePasswordRequest {

    @NotBlank(message = "请输入原密码")
    private String oldPassword;

    /**
     * 长度与构成统一交给 PasswordPolicy 判：它能把「第几位不合规」带回前端，
     * 这里只留一个上限防止超长串打过来。
     */
    @NotBlank(message = "请输入新密码")
    @Size(max = 200, message = "新密码太长")
    private String newPassword;
}
