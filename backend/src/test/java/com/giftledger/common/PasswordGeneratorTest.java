package com.giftledger.common;

import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 随机口令：系统发给人的口令必须自己能通过口令策略，否则本人改密码时会被提示一堆违规。
 */
class PasswordGeneratorTest {

    @Test
    void 长度固定16位() {
        for (int i = 0; i < 50; i++) {
            assertEquals(PasswordGenerator.LENGTH, PasswordGenerator.random().length());
        }
    }

    @RepeatedTest(20)
    void 生成的口令自身能通过策略() {
        String pwd = PasswordGenerator.random();
        assertTrue(PasswordPolicy.passes(pwd, null, null), "系统生成的随机口令必须能过策略：" + pwd);
    }

    @Test
    void 只含大小写字母与数字且不含易混字符() {
        for (int i = 0; i < 50; i++) {
            String pwd = PasswordGenerator.random();
            assertTrue(pwd.chars().anyMatch(Character::isLowerCase));
            assertTrue(pwd.chars().anyMatch(Character::isUpperCase));
            assertTrue(pwd.chars().anyMatch(Character::isDigit));
            // 手抄时的易混字符一个都不出现
            assertFalse(pwd.matches(".*[0O1lI].*"), "出现了易混字符：" + pwd);
        }
    }
}
