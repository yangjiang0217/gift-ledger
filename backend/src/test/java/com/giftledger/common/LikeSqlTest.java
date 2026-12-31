package com.giftledger.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * 搜索关键字的 LIKE 转义：不转义时搜「%」等于搜全部、搜「a_b」会连「axb」一起搜出来。
 */
class LikeSqlTest {

    @Test
    void 空值原样返回() {
        assertNull(LikeSql.escape(null));
        assertEquals("", LikeSql.escape(""));
    }

    @Test
    void 普通关键字不动() {
        assertEquals("张三", LikeSql.escape("张三"));
        assertEquals("幸福小区3-2-501", LikeSql.escape("幸福小区3-2-501"));
    }

    @Test
    void 百分号与下划线各加一个反斜杠() {
        assertEquals("100\\%", LikeSql.escape("100%"));
        assertEquals("a\\_b", LikeSql.escape("a_b"));
        assertEquals("\\%\\_", LikeSql.escape("%_"));
    }

    @Test
    void 反斜杠先加倍再转义通配符() {
        // 先处理 \ 再加通配符的转义，顺序颠倒会把补出来的反斜杠又转一遍
        assertEquals("a\\\\\\%b", LikeSql.escape("a\\%b"));
        assertEquals("\\\\", LikeSql.escape("\\"));
    }
}
