package com.giftledger.common;

import java.security.SecureRandom;

/**
 * 随机口令生成器：新账号、重置密码、首次初始化管理员都用它。
 *
 * 生成出来的口令必须自己能过 {@link PasswordPolicy}，否则前端边输边校验的提示
 * 会和「系统刚给我的密码」互相打脸，用户改密码时反而被指一堆违规。
 */
public final class PasswordGenerator {

    /** 长度固定 16 位：家人手抄一次即可，同时远超 12 位下限 */
    public static final int LENGTH = 16;

    /** 字符集去掉 0O1lI 这类容易看错的字符，手抄时不容易抄错 */
    private static final String CHARS = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    /** 最多重试次数：随机串偶然撞上 abc、qwe、111 这类模式时换一个，避免策略与字符集互相打脸成死循环 */
    private static final int MAX_TRIES = 200;

    private static final SecureRandom RANDOM = new SecureRandom();

    private PasswordGenerator() {
    }

    public static String random() {
        for (int tryIndex = 0; tryIndex < MAX_TRIES; tryIndex++) {
            StringBuilder sb = new StringBuilder(LENGTH);
            for (int i = 0; i < LENGTH; i++) {
                sb.append(CHARS.charAt(RANDOM.nextInt(CHARS.length())));
            }
            String pwd = sb.toString();
            boolean hasLower = pwd.chars().anyMatch(Character::isLowerCase);
            boolean hasUpper = pwd.chars().anyMatch(Character::isUpperCase);
            boolean hasDigit = pwd.chars().anyMatch(Character::isDigit);
            if (hasLower && hasUpper && hasDigit && PasswordPolicy.passes(pwd, null, null)) {
                return pwd;
            }
        }
        throw new BizException("随机密码生成失败，请重试");
    }
}
