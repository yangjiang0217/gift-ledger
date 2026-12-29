package com.giftledger.dto;

import com.giftledger.entity.SysUser;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 对外返回的用户信息：只放界面要显示的东西。
 * 密码哈希和密码版本号属于服务端凭证，任何接口都不往外带，
 * 一旦跟着列表返回，浏览器、代理、日志里就都留了一份。
 */
@Data
public class UserVO {

    private Long id;
    private String username;
    private String realName;
    private String role;
    private Integer status;
    private String avatar;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public static UserVO of(SysUser user) {
        if (user == null) {
            return null;
        }
        UserVO vo = new UserVO();
        vo.setId(user.getId());
        vo.setUsername(user.getUsername());
        vo.setRealName(user.getRealName());
        vo.setRole(user.getRole());
        vo.setStatus(user.getStatus());
        vo.setAvatar(user.getAvatar());
        vo.setCreatedAt(user.getCreatedAt());
        vo.setUpdatedAt(user.getUpdatedAt());
        return vo;
    }
}
