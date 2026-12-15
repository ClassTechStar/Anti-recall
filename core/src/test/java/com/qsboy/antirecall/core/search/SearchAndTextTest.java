/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.search;

import com.qsboy.antirecall.core.parse.DedupKey;
import com.qsboy.antirecall.core.parse.TextNormalizer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SearchAndTextTest {

    @Test
    void buildsFullPinyinAndInitials() {
        assertEquals("zhangsan", Pinyin.full("张三"));
        assertEquals("zs", Pinyin.initials("张三"));
        assertEquals("zhangsanabc123", Pinyin.full("张三abc123"));
        assertEquals("zsabc123", Pinyin.initials("张三abc123"));
        assertEquals("", Pinyin.full(""));
        assertEquals("", Pinyin.initials(null));
    }

    @Test
    void segmentsCjkAndBuildsPhraseQueries() {
        assertEquals("你 好 world 2026", SearchTokenizer.segment("你好 world 2026"));
        assertEquals("\"你 好\"", SearchTokenizer.matchQuery("你好"));
        assertEquals("zhang*", SearchTokenizer.matchQuery("zhang"));
        assertEquals("\"张 三\" hi*", SearchTokenizer.matchQuery("张三 hi"));
        assertEquals("", SearchTokenizer.matchQuery("   "));
        assertTrue(SearchTokenizer.segment("zhangsan 张三").contains("zhang"));
    }

    @Test
    void normalizesWhitespaceFullWidthZeroWidthAndEmoji() {
        assertEquals("ABC 123", TextNormalizer.normalize("ＡＢＣ\u3000１２３"));
        assertEquals("你好", TextNormalizer.normalize(" 你\u200B好 "));
        assertEquals("hi[emoji]", TextNormalizer.normalize("hi😀\uFE0F"));
        assertEquals("", TextNormalizer.normalize(null));
    }

    @Test
    void detectsNearDuplicatesOnlyForLongerTexts() {
        assertTrue(TextNormalizer.isNearDuplicate(
                "今天晚上八点在公司楼下的大门口见面吧", "今天晚上八点在公司楼下的大门口见面啦"));
        assertFalse(TextNormalizer.isNearDuplicate("message-1", "message-2"));
        assertTrue(TextNormalizer.isNearDuplicate("同一句话", "同一句话"));
        assertFalse(TextNormalizer.isNearDuplicate(
                "今天晚上八点在公司楼下的大门口见面吧", "明天上午完全不同内容呀呀呀呀呀呀呀"));
    }

    @Test
    void dedupKeyUsesNormalizedText() {
        String a = DedupKey.of("pkg", "conv", "sender", "你好  世界", 1_700_000_000_000L);
        String b = DedupKey.of("pkg", "conv", "sender", "你好 世界", 1_700_000_000_000L);
        String c = DedupKey.of("pkg", "conv", "sender", "你好 世界", 1_700_000_010_000L);
        assertEquals(a, b);
        assertFalse(a.equals(c));
    }

    @Test
    void editDistanceCapsAtThreshold() {
        assertEquals(0, TextNormalizer.editDistance("abc", "abc", 2));
        assertEquals(1, TextNormalizer.editDistance("abc", "abd", 2));
        assertEquals(3, TextNormalizer.editDistance("abc", "xyz", 2));
        assertEquals(1, TextNormalizer.editDistance("你好吗", "你好", 2));
    }
}
