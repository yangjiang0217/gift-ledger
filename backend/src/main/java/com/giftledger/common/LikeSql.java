package com.giftledger.common;

/**
 * LIKE 的通配符转义。
 *
 * 用户搜「100%」「a_b」这种带通配符的串时，直接把关键字拼进 LIKE 会被 MySQL 当成通配符，
 * 于是搜「%」等于搜所有、搜「_」也等于搜所有，结果和关键字对不上。
 * MySQL 的 LIKE 默认转义符就是反斜杠，所以把 \ % _ 三个字符各前置一个 \ 即可，不用再写 ESCAPE 子句。
 */
public final class LikeSql {

    private LikeSql() {
    }

    public static String escape(String raw) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
