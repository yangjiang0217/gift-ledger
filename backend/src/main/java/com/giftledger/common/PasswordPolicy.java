package com.giftledger.common;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 口令强度策略：只做判定，不碰存储。
 *
 * 规则（与前端 utils/passwordPolicy.js 保持一致，后端为权威）：
 * 1. 长度 12–64 位
 * 2. 大写、小写、数字、符号四类里至少三类
 * 2b. 只许英文可见字符（0x21–0x7E）：中文、全角符号、空格、emoji 一律拒
 * 2c. UTF-8 字节数不超过 72（BCrypt 只认前 72 字节）；只许英文字符后这条仅作兜底
 * 3. 键盘上横向、纵向、斜向连着的 3 个以上按键（qwe / asd / qaz / 147 / 159 …）
 * 4. 连续数字，步长 ±1 与 ±2（123 / 321 / 135 / 987 …）
 * 5. 连续字母，步长 ±1（abc / cba …）
 * 6. 同一个字符连 3 个以上（aaa / 111 …）
 * 7. 整串由一个不超过 4 位的片段重复而成（abcabc / 121212 …）
 * 8. 常见弱口令字典
 * 9. 整串就是 8 位日期，或整串就是 11 位手机号
 * 10. 整串等于账号名，或整串等于姓名
 *
 * 位置一律用 1 起的下标回给前端，前端只按位置标红，不回显密码内容。
 */
public final class PasswordPolicy {

    public static final int MIN_LENGTH = 12;
    public static final int MAX_LENGTH = 64;
    /**
     * 字节上限：BCrypt 只认前 72 字节，超出的部分被静默丢弃。
     * 实测「口令」×30 + Tq7#（64 字符 / 184 字节）能加密，但只改 72 字节之后的内容照样能登录，
     * 所以这里按字节卡死，中文一个字算 3 字节，最多 24 个汉字。
     */
    public static final int MAX_BYTES = 72;

    /** 连续序列与键盘路线的判定门槛：3 个字符起算违规 */
    private static final int SEQ_MIN = 3;
    /** 键盘路线最长检查到 8 个字符，再长就必须先命中其中的 3 连，避免路径表爆炸 */
    private static final int KEYBOARD_MAX = 8;
    /** 短块重复：片段长度不超过 4 */
    private static final int BLOCK_MAX = 4;

    private static final Set<String> WEAK = Set.of(
            "123456", "1234567", "12345678", "123456789", "1234567890",
            "password", "password1", "passw0rd", "p@ssw0rd", "admin", "admin123", "admin1234",
            "qwerty", "qwertyuiop", "qwe123", "123qwe", "1qaz2wsx", "zaq12wsx", "qazwsx",
            "abc123", "abcd1234", "a123456", "iloveyou", "letmein", "welcome", "monkey",
            "dragon", "sunshine", "princess", "football", "baseball", "superman",
            "woaini", "woaini1314", "5201314", "88888888", "11111111", "00000000",
            "giftledger", "giftledger123", "renshen", "renqing", "zhangben");

    /** 所有被判定为“键盘上连着”的 3–8 位片段，启动时生成一次 */
    private static final Set<String> KEYBOARD_PATHS = buildKeyboardPaths();

    private PasswordPolicy() {
    }

    public enum Code {
        /** 长度不在 12–64 */
        LENGTH,
        /** 按 UTF-8 字节算超过 72（BCrypt 只认前 72 字节）；现在只许英文字符，这条退化成兜底 */
        BYTE_LENGTH,
        /** 出现中文、全角符号、空格、emoji 等非英文可见字符 */
        ILLEGAL_CHAR,
        /** 字符类别不足三类 */
        CATEGORY,
        /** 键盘横/纵/斜连排 */
        KEYBOARD_PATH,
        /** 连续数字（步长 ±1 / ±2） */
        SEQ_DIGIT,
        /** 连续字母（步长 ±1） */
        SEQ_LETTER,
        /** 同一字符连 3 个以上 */
        SAME_CHAR_RUN,
        /** 短片段整串重复 */
        BLOCK_REPEAT,
        /** 命中常见弱口令 */
        WEAK_DICTIONARY,
        /** 整串是 8 位日期 */
        DATE_LIKE,
        /** 整串是 11 位手机号 */
        PHONE_LIKE,
        /** 整串等于账号名或姓名 */
        ACCOUNT_LIKE
    }

    /** 一条违规：规则码 + 起止位置（1 起，含两端） */
    public static final class Violation {

        private final Code code;
        private final int start;
        private final int end;

        public Violation(Code code, int start, int end) {
            this.code = code;
            this.start = start;
            this.end = end;
        }

        public Code getCode() {
            return code;
        }

        public int getStart() {
            return start;
        }

        public int getEnd() {
            return end;
        }
    }

    /**
     * 校验口令，返回全部违规项；空列表表示通过。
     *
     * @param pwd      待校验的明文口令
     * @param username 账号名，可为 null（系统生成随机密码时没有上下文）
     * @param realName 姓名，可为 null
     */
    public static List<Violation> check(String pwd, String username, String realName) {
        List<Violation> out = new ArrayList<>();
        if (pwd == null || pwd.isEmpty()) {
            out.add(new Violation(Code.LENGTH, 0, 0));
            return out;
        }
        int len = pwd.length();
        if (len < MIN_LENGTH || len > MAX_LENGTH) {
            out.add(new Violation(Code.LENGTH, 1, len));
        }
        // 字符数够了但字节超了：多字节字符（中文）会，后面部分 BCrypt 根本不看
        int byteStart = byteOverflowStart(pwd);
        if (byteStart > 0) {
            out.add(new Violation(Code.BYTE_LENGTH, byteStart, len));
        }

        // 只许可见的英文字符：中文、全角符号、空格、emoji 一律拒（有些手机输入法会悄悄带全角）
        mergeInto(out, Code.ILLEGAL_CHAR, illegalCharHits(pwd));

        String lower = pwd.toLowerCase(Locale.ROOT);

        if (categories(pwd) < 3) {
            out.add(new Violation(Code.CATEGORY, 1, len));
        }
        // 弱口令不只看整串，还要看「常见词 + 尾巴数字/符号」这种最常见的加料写法
        if (WEAK.contains(lower) || WEAK.contains(stem(lower))) {
            out.add(new Violation(Code.WEAK_DICTIONARY, 1, len));
        }

        mergeInto(out, Code.KEYBOARD_PATH, keyboardHits(lower, len));
        mergeInto(out, Code.SEQ_DIGIT, digitRunHits(lower));
        mergeInto(out, Code.SEQ_LETTER, letterRunHits(lower));
        mergeInto(out, Code.SAME_CHAR_RUN, sameCharHits(lower));

        int blockLen = repeatedBlockLength(lower);
        if (blockLen > 0) {
            out.add(new Violation(Code.BLOCK_REPEAT, 1, len));
        }
        if (looksLikeDate(lower)) {
            out.add(new Violation(Code.DATE_LIKE, 1, len));
        }
        if (looksLikePhone(lower)) {
            out.add(new Violation(Code.PHONE_LIKE, 1, len));
        }
        if (username != null && !username.isBlank() && lower.equals(username.toLowerCase(Locale.ROOT))) {
            out.add(new Violation(Code.ACCOUNT_LIKE, 1, len));
        }
        if (realName != null && !realName.isBlank() && pwd.equals(realName)) {
            out.add(new Violation(Code.ACCOUNT_LIKE, 1, len));
        }
        return out;
    }

    public static boolean passes(String pwd, String username, String realName) {
        return check(pwd, username, realName).isEmpty();
    }

    /**
     * 登录侧拦字符：只认 0x21–0x7E 的可见英文字符，中文、全角、emoji、空格、制表符等都算违规。
     * 与设置新密码同一套字符口径，但登录只判字符、不判强度，
     * 否则老口令的人会被长度/连排这些规则挡在门外。
     */
    public static boolean hasIllegalLoginChar(String pwd) {
        if (pwd == null) {
            return false;
        }
        for (int i = 0; i < pwd.length(); i++) {
            char c = pwd.charAt(i);
            if (c <= 0x20 || c >= 0x7F) {
                return true;
            }
        }
        return false;
    }

    /**
     * 找出所有非「可见英文字符」的位置：只认 0x21–0x7E（英文、数字、键盘上的英文符号），
     * 空格、中文、全角、emoji 都算违规。相邻的合成一段，避免提示刷一屏。
     */
    static List<int[]> illegalCharHits(String pwd) {
        List<int[]> hits = new ArrayList<>();
        int start = 0;
        int end = 0;
        for (int i = 0; i < pwd.length(); i++) {
            char c = pwd.charAt(i);
            boolean ok = c > 0x20 && c < 0x7F;
            if (ok) {
                if (start > 0) {
                    hits.add(new int[]{start, end});
                    start = 0;
                }
            } else {
                if (start == 0) {
                    start = i + 1;
                }
                end = i + 1;
            }
        }
        if (start > 0) {
            hits.add(new int[]{start, end});
        }
        return hits;
    }

    /**
     * 找出第一个让累计 UTF-8 字节数超过 MAX_BYTES 的字符位置（1 起）；
     * 没超就返回 0。中文、emoji 都按真实字节算。
     */
    static int byteOverflowStart(String pwd) {
        int bytes = 0;
        int i = 0;
        while (i < pwd.length()) {
            int cp = pwd.codePointAt(i);
            int w = cp <= 0x7F ? 1 : cp <= 0x7FF ? 2 : cp <= 0xFFFF ? 3 : 4;
            if (bytes + w > MAX_BYTES) {
                return i + 1;
            }
            bytes += w;
            i += Character.charCount(cp);
        }
        return 0;
    }

    /** 去掉尾部数字和符号后的「词干」，用于识别 qwertyuiop12、password! 这类加料弱口令 */    private static String stem(String lower) {
        int end = lower.length();
        while (end > 0) {
            char c = lower.charAt(end - 1);
            if (Character.isDigit(c) || !Character.isLetterOrDigit(c)) {
                end--;
            } else {
                break;
            }
        }
        String s = lower.substring(0, end);
        return s.length() >= 5 ? s : lower;
    }

    private static int categories(String pwd) {
        boolean lower = false;
        boolean upper = false;
        boolean digit = false;
        boolean symbol = false;
        for (char c : pwd.toCharArray()) {
            if (c >= 'a' && c <= 'z') {
                lower = true;
            } else if (c >= 'A' && c <= 'Z') {
                upper = true;
            } else if (c >= '0' && c <= '9') {
                digit = true;
            } else {
                symbol = true;
            }
        }
        return (lower ? 1 : 0) + (upper ? 1 : 0) + (digit ? 1 : 0) + (symbol ? 1 : 0);
    }

    /** 键盘路线：逐个起点取 3–8 位的子串查表 */
    private static List<int[]> keyboardHits(String lower, int len) {
        List<int[]> hits = new ArrayList<>();
        int maxSpan = Math.min(KEYBOARD_MAX, len);
        for (int span = SEQ_MIN; span <= maxSpan; span++) {
            for (int i = 0; i + span <= len; i++) {
                if (KEYBOARD_PATHS.contains(lower.substring(i, i + span))) {
                    hits.add(new int[]{i + 1, i + span});
                }
            }
        }
        return hits;
    }

    /** 连续数字：三连起步长恒为 ±1 或 ±2 */
    private static List<int[]> digitRunHits(String lower) {
        List<int[]> hits = new ArrayList<>();
        int n = lower.length();
        for (int i = 0; i + SEQ_MIN <= n; i++) {
            char c0 = lower.charAt(i);
            char c1 = lower.charAt(i + 1);
            char c2 = lower.charAt(i + 2);
            if (!isDigit(c0) || !isDigit(c1) || !isDigit(c2)) {
                continue;
            }
            int d0 = c0 - '0';
            int d1 = c1 - '0';
            int d2 = c2 - '0';
            int step = d1 - d0;
            if (step == d2 - d1 && (Math.abs(step) == 1 || Math.abs(step) == 2)) {
                hits.add(new int[]{i + 1, i + SEQ_MIN});
            }
        }
        return hits;
    }

    /** 连续字母：步长 ±1，不区分大小写 */
    private static List<int[]> letterRunHits(String lower) {
        List<int[]> hits = new ArrayList<>();
        int n = lower.length();
        for (int i = 0; i + SEQ_MIN <= n; i++) {
            char c0 = lower.charAt(i);
            char c1 = lower.charAt(i + 1);
            char c2 = lower.charAt(i + 2);
            if (!isLetter(c0) || !isLetter(c1) || !isLetter(c2)) {
                continue;
            }
            int d0 = c0;
            int d1 = c1;
            int d2 = c2;
            int step = d1 - d0;
            if (step == d2 - d1 && Math.abs(step) == 1) {
                hits.add(new int[]{i + 1, i + SEQ_MIN});
            }
        }
        return hits;
    }

    /** 同一字符连 3 个以上 */
    private static List<int[]> sameCharHits(String lower) {
        List<int[]> hits = new ArrayList<>();
        int n = lower.length();
        int i = 0;
        while (i < n) {
            int j = i;
            while (j + 1 < n && lower.charAt(j + 1) == lower.charAt(i)) {
                j++;
            }
            if (j - i + 1 >= SEQ_MIN) {
                hits.add(new int[]{i + 1, j + 1});
            }
            i = j + 1;
        }
        return hits;
    }

    /** 整串是否由一个 ≤4 位片段重复而成，返回片段长度，0 表示不是 */
    private static int repeatedBlockLength(String lower) {
        int n = lower.length();
        for (int block = 1; block <= BLOCK_MAX; block++) {
            if (n <= block || n % block != 0) {
                continue;
            }
            String head = lower.substring(0, block);
            boolean repeated = true;
            for (int i = block; i < n; i += block) {
                if (!lower.startsWith(head, i)) {
                    repeated = false;
                    break;
                }
            }
            if (repeated) {
                return block;
            }
        }
        return 0;
    }

    private static boolean looksLikeDate(String lower) {
        if (lower.length() != 8 || !allDigits(lower)) {
            return false;
        }
        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("uuuuMMdd").withResolverStyle(ResolverStyle.STRICT);
        try {
            LocalDate d = LocalDate.parse(lower, fmt);
            int year = d.getYear();
            return year >= 1900 && year <= 2099;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static boolean looksLikePhone(String lower) {
        if (lower.length() != 11 || !allDigits(lower)) {
            return false;
        }
        char second = lower.charAt(1);
        return lower.charAt(0) == '1' && second >= '3' && second <= '9';
    }

    private static boolean allDigits(String s) {
        for (int i = 0; i < s.length(); i++) {
            if (!isDigit(s.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static boolean isLetter(char c) {
        return c >= 'a' && c <= 'z';
    }

    /** 同一规则的多条命中合并成不重叠的区间，避免前端提示刷一屏 */
    private static void mergeInto(List<Violation> out, Code code, List<int[]> hits) {
        if (hits.isEmpty()) {
            return;
        }
        hits.sort((a, b) -> a[0] == b[0] ? a[1] - b[1] : a[0] - b[0]);
        int start = hits.get(0)[0];
        int end = hits.get(0)[1];
        for (int i = 1; i < hits.size(); i++) {
            int[] h = hits.get(i);
            if (h[0] <= end) {
                end = Math.max(end, h[1]);
            } else {
                out.add(new Violation(code, start, end));
                start = h[0];
                end = h[1];
            }
        }
        out.add(new Violation(code, start, end));
    }

    /**
     * 用「键盘网格 + 八方向」生成全部 3–8 位路线，而不是手写黑名单：
     * 以后要支持别的键盘布局，只改这里的网格数据。
     */
    private static Set<String> buildKeyboardPaths() {
        Set<String> paths = new HashSet<>();
        // 主键盘三排 + 数字行
        addGrid(paths, "qwertyuiop", "asdfghjkl", "zxcvbnm");
        addGrid(paths, "1234567890");
        // 小键盘：789 / 456 / 123 / 0（空格表示没有键）
        addGrid(paths, "789", "456", "123", " 0 ");
        return paths;
    }

    private static void addGrid(Set<String> paths, String... rows) {
        Map<Character, int[]> cells = new LinkedHashMap<>();
        for (int r = 0; r < rows.length; r++) {
            String row = rows[r];
            for (int c = 0; c < row.length(); c++) {
                char ch = row.charAt(c);
                if (ch != ' ') {
                    cells.putIfAbsent(ch, new int[]{r, c});
                }
            }
        }
        int[][] dirs = {{-1, -1}, {-1, 0}, {-1, 1}, {0, -1}, {0, 1}, {1, -1}, {1, 0}, {1, 1}};
        for (Map.Entry<Character, int[]> entry : cells.entrySet()) {
            int r0 = entry.getValue()[0];
            int c0 = entry.getValue()[1];
            for (int[] dir : dirs) {
                StringBuilder sb = new StringBuilder().append(entry.getKey());
                int r = r0;
                int c = c0;
                for (int step = 1; step < KEYBOARD_MAX; step++) {
                    r += dir[0];
                    c += dir[1];
                    char next = cellAt(rows, r, c);
                    if (next == 0) {
                        break;
                    }
                    sb.append(next);
                    if (sb.length() >= SEQ_MIN) {
                        paths.add(sb.toString());
                    }
                }
            }
        }
    }

    private static char cellAt(String[] rows, int r, int c) {
        if (r < 0 || r >= rows.length) {
            return 0;
        }
        String row = rows[r];
        if (c < 0 || c >= row.length()) {
            return 0;
        }
        char ch = row.charAt(c);
        return ch == ' ' ? 0 : ch;
    }
}
