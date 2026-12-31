package com.giftledger.common;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 口令策略用例：用户点名要拦的每一条都在这里，改动策略必须同步这里
 */
class PasswordPolicyTest {

    private static Set<PasswordPolicy.Code> codes(String pwd) {
        return PasswordPolicy.check(pwd, null, null).stream()
                .map(PasswordPolicy.Violation::getCode)
                .collect(Collectors.toSet());
    }

    private static Set<PasswordPolicy.Code> codes(String pwd, String username, String realName) {
        return PasswordPolicy.check(pwd, username, realName).stream()
                .map(PasswordPolicy.Violation::getCode)
                .collect(Collectors.toSet());
    }

    private static void expectReject(String pwd, PasswordPolicy.Code code) {
        Set<PasswordPolicy.Code> got = codes(pwd);
        assertTrue(got.contains(code), "应命中 " + code + "，实际 " + got + "，密码=" + pwd);
    }

    @Test
    void 合规密码应通过() {
        assertTrue(PasswordPolicy.passes("Tq7#kVm9!Lr2x", null, null));
        assertTrue(PasswordPolicy.passes("Kp4$Wd8!Ns3#Ym", null, null));
    }

    @Test
    void 太短或太长都拒() {
        expectReject("Aa1!Aa1!", PasswordPolicy.Code.LENGTH);
        expectReject("Aa1!".repeat(17), PasswordPolicy.Code.LENGTH);
    }

    @Test
    void 字符类别不足三类拒() {
        expectReject("123456789012", PasswordPolicy.Code.CATEGORY);
        expectReject("abcdefghijkl", PasswordPolicy.Code.CATEGORY);
    }

    @Test
    void 登录侧只判字符不判强度() {
        assertTrue(PasswordPolicy.hasIllegalLoginChar("abc口令"));
        assertTrue(PasswordPolicy.hasIllegalLoginChar("Ｔｑ７"));
        assertTrue(PasswordPolicy.hasIllegalLoginChar("ab😀c"));
        assertTrue(PasswordPolicy.hasIllegalLoginChar("abc 123"));   // 中间空格
        assertTrue(PasswordPolicy.hasIllegalLoginChar(" admin123")); // 首部空格
        assertTrue(PasswordPolicy.hasIllegalLoginChar("admin123\t"));
        assertFalse(PasswordPolicy.hasIllegalLoginChar("admin123"));
        assertFalse(PasswordPolicy.hasIllegalLoginChar("Tq7#kVm9!Lr2x"));
        assertFalse(PasswordPolicy.hasIllegalLoginChar(null));
    }

    @Test
    void 中文与全角空格表情一律拒() {
        expectReject("口令Tq7#kVm9Lr2x", PasswordPolicy.Code.ILLEGAL_CHAR);
        expectReject("Tq7 kVm9 Lr2x", PasswordPolicy.Code.ILLEGAL_CHAR);       // 空格
        expectReject("Ｔｑ７#kVm9Lr2x", PasswordPolicy.Code.ILLEGAL_CHAR);      // 全角字母数字
        expectReject("Tq7😀kVm9Lr2x", PasswordPolicy.Code.ILLEGAL_CHAR);       // emoji
        // 位置要指对：中文在前两位就报 1–2
        PasswordPolicy.Violation v = PasswordPolicy.check("口令Tq7#kVm9Lr2x", null, null).stream()
                .filter(x -> x.getCode() == PasswordPolicy.Code.ILLEGAL_CHAR).findFirst().orElseThrow();
        assertEquals(1, v.getStart());
        assertEquals(2, v.getEnd());
        // 纯英文、数字、英文符号照常能过
        assertTrue(PasswordPolicy.passes("Rp4$Wk8!Nt2#Yh", null, null));
        assertTrue(PasswordPolicy.passes("Tq7#kVm9!Lr2x", null, null));
    }

    @Test
    void 按字节算超过72拒_这条现在只作兜底() {
        // 64 字符但 184 字节：BCrypt 只认前 72 字节，改 72 字节之后的内容照样能登录，必须拒
        Set<PasswordPolicy.Code> got = codes("口令".repeat(30) + "Tq7#");
        assertTrue(got.contains(PasswordPolicy.Code.BYTE_LENGTH), "实际 " + got);
        // 24 个汉字即使不超字节，也会先被「只许英文字符」拦掉
        Set<PasswordPolicy.Code> han = codes("口令".repeat(10) + "Tq7");
        assertTrue(han.contains(PasswordPolicy.Code.ILLEGAL_CHAR), "实际 " + han);
        // 72 字节整的那个汉字串要报在第 25 位
        List<PasswordPolicy.Violation> vs = PasswordPolicy.check("口令".repeat(30) + "Tq7#", null, null);
        PasswordPolicy.Violation byteOne = vs.stream()
                .filter(v -> v.getCode() == PasswordPolicy.Code.BYTE_LENGTH).findFirst().orElseThrow();
        assertEquals(25, byteOne.getStart());
    }

    @Test
    void 键盘横向纵向斜向连排都拒() {
        expectReject("Qw3#QWErt9", PasswordPolicy.Code.KEYBOARD_PATH);   // qwe 横排
        expectReject("As9#DSA7mV", PasswordPolicy.Code.KEYBOARD_PATH);   // asd 横排
        expectReject("Za9#QAZ2kL", PasswordPolicy.Code.KEYBOARD_PATH);   // qaz 竖排
        expectReject("Ed9#EDC4mN", PasswordPolicy.Code.KEYBOARD_PATH);   // edc 竖排
    }

    @Test
    void 小键盘连排都拒_用户点名的那几串() {
        expectReject("Tr7#147258369", PasswordPolicy.Code.KEYBOARD_PATH);  // 147258369
        expectReject("Tr7#963852741", PasswordPolicy.Code.KEYBOARD_PATH);  // 963852741
        expectReject("Tr7#741852963", PasswordPolicy.Code.KEYBOARD_PATH);  // 741852963
        expectReject("Tr7#159357951", PasswordPolicy.Code.KEYBOARD_PATH);  // 斜向
        expectReject("Tr7#123456789", PasswordPolicy.Code.KEYBOARD_PATH);  // 横排
    }

    @Test
    void 连续数字步长正负一和正负二都拒() {
        expectReject("Xq7#1234abcd", PasswordPolicy.Code.SEQ_DIGIT);  // +1
        expectReject("Xq7#9876abcd", PasswordPolicy.Code.SEQ_DIGIT);  // -1
        expectReject("Xq7#1357abcd", PasswordPolicy.Code.SEQ_DIGIT);  // +2
        expectReject("Xq7#7531abcd", PasswordPolicy.Code.SEQ_DIGIT);  // -2
        expectReject("Tr7#654Qw9!Zm", PasswordPolicy.Code.SEQ_DIGIT); // 654
        expectReject("Tr7#321Qw9!Zm", PasswordPolicy.Code.SEQ_DIGIT); // 321
    }

    @Test
    void 连续字母正反都拒() {
        expectReject("Abc7#Qw9!Zm4", PasswordPolicy.Code.SEQ_LETTER); // abc
        expectReject("Cba7#Qw9!Zm4", PasswordPolicy.Code.SEQ_LETTER); // cba
        expectReject("Zyx7#Qw9!Zm4", PasswordPolicy.Code.SEQ_LETTER); // zyx
    }

    @Test
    void 同一字符连三个以上拒() {
        expectReject("Aaa7#Qw9!Zm4", PasswordPolicy.Code.SAME_CHAR_RUN);
        expectReject("Tr7#111Qw9!Zm", PasswordPolicy.Code.SAME_CHAR_RUN);
    }

    @Test
    void 短片段整串重复拒() {
        expectReject("Ab12Ab12Ab12", PasswordPolicy.Code.BLOCK_REPEAT);
        expectReject("Tr7#Tr7#Tr7#Tr7#", PasswordPolicy.Code.BLOCK_REPEAT);
    }

    @Test
    void 弱口令字典拒() {
        expectReject("giftledger123", PasswordPolicy.Code.WEAK_DICTIONARY);
        expectReject("QWERTYUIOP12", PasswordPolicy.Code.WEAK_DICTIONARY);
    }

    @Test
    void 账号名或姓名相同拒() {
        Set<PasswordPolicy.Code> got = codes("zhangsan", "zhangsan", null);
        assertTrue(got.contains(PasswordPolicy.Code.ACCOUNT_LIKE), "实际 " + got);
        Set<PasswordPolicy.Code> got2 = codes("ZhangSan", "zhangsan", null);
        assertTrue(got2.contains(PasswordPolicy.Code.ACCOUNT_LIKE), "账号名比较不区分大小写，实际 " + got2);
        Set<PasswordPolicy.Code> got3 = codes("WangWu", "someone", "WangWu");
        assertTrue(got3.contains(PasswordPolicy.Code.ACCOUNT_LIKE), "实际 " + got3);
    }

    @Test
    void 日期与手机号形状只在整串相等时命中() {
        // 12 位下限之下这两种形状本身就会被长度规则先拦掉，这里只验证判定逻辑存在且只认整串
        assertTrue(codes("19900101").contains(PasswordPolicy.Code.DATE_LIKE));
        assertTrue(codes("13800138000").contains(PasswordPolicy.Code.PHONE_LIKE));
        // 包含但不等整串时不再单独命中（长度已由别处把关）
        assertFalse(codes("Xq7#19900101Zm").contains(PasswordPolicy.Code.DATE_LIKE));
        assertFalse(codes("Xq7#13800138000").contains(PasswordPolicy.Code.PHONE_LIKE));
    }

    @Test
    void 违规项要带回位置且位置在串内() {
        List<PasswordPolicy.Violation> list = PasswordPolicy.check("Tr7#147Qw9!Zm", null, null);
        assertFalse(list.isEmpty());
        for (PasswordPolicy.Violation v : list) {
            assertTrue(v.getStart() >= 1, "起始位置必须 1 起");
            assertTrue(v.getEnd() >= v.getStart(), "结束位置不能小于起始");
            assertTrue(v.getEnd() <= 13, "位置不能超出密码长度：" + v.getStart() + "-" + v.getEnd());
        }
    }

    @Test
    void 随机密码生成器的字符集能产出合规串() {
        // 与 SysUserService.randomPassword 相同的字符池与长度，抽样验证策略不会把它全否掉
        String pool = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";
        int ok = 0;
        java.security.SecureRandom rnd = new java.security.SecureRandom();
        for (int t = 0; t < 200; t++) {
            StringBuilder sb = new StringBuilder(16);
            for (int i = 0; i < 16; i++) {
                sb.append(pool.charAt(rnd.nextInt(pool.length())));
            }
            if (PasswordPolicy.passes(sb.toString(), null, null)) {
                ok++;
            }
        }
        assertTrue(ok > 100, "200 次抽样里合规数应远超一半，实际 " + ok);
    }
}
