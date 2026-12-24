package com.giftledger.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 自己修改个人信息：姓名与头像
 */
@Data
public class ProfileUpdateRequest {

    @NotBlank(message = "姓名不能为空")
    @Size(max = 50, message = "姓名最多 50 字")
    private String realName;

    /** 头像：预置头像标识（如 g1）或自定义图片的 dataURL，可空表示用姓名首字 */
    private String avatar;
}
