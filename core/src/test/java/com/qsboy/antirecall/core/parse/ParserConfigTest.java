/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.model.MessageKind;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParserConfigTest {

    private static final String CUSTOM_JSON = "{"
            + "\"id\":\"custom-2026.2\","
            + "\"version\":\"2026.2\","
            + "\"targetPackage\":\"com.example.chat\","
            + "\"displayName\":\"Custom\","
            + "\"groupTitlePattern\":\".*[（(]\\\\d+[)）]$\","
            + "\"groupCountSuffixPattern\":\"[（(]\\\\d+[)）]$\","
            + "\"senderPrefixPattern\":\"^(.{1,24}?)[:：]\\\\s*(.+)$\","
            + "\"hiddenTextPatterns\":[\"^你收到了一条消息$\"],"
            + "\"recallTextPatterns\":[\"^(.{1,40}?)\\\\s*撤回了消息$\"],"
            + "\"selfNames\":[\"我\"],"
            + "\"allowedCategories\":[\"msg\"],"
            + "\"kindPatterns\":[{\"kind\":\"IMAGE\",\"pattern\":\"^\\\\[图片\\\\]\"}],"
            + "\"maxMessagesPerNotification\":3"
            + "}";

    @Test
    void loadsCustomParserAndNormalizesGroupTitle() throws Exception {
        ParserConfig config = ParserConfig.fromJson(new StringReader(CUSTOM_JSON));
        ParserRegistry registry = ParserRegistry.of(List.of(config));

        assertEquals("custom-2026.2", config.getId());
        assertEquals("家庭群", config.normalizeTitle("家庭群(3)"));
        assertEquals("张三", config.splitSender("张三: 在吗").getSenderName());
        assertEquals(MessageKind.IMAGE, config.inferKind("[图片]", null, null));
        assertTrue(config.isRecallText("张三撤回了消息"));
        assertEquals("custom-2026.2", registry.resolve("com.example.chat").getId());
        assertEquals("2026.2", registry.resolve("com.example.chat").getVersion());
    }

    @Test
    void rejectsUnknownMessageKind() {
        String invalid = CUSTOM_JSON.replace("\"IMAGE\"", "\"NOT_A_KIND\"");
        assertThrows(IllegalArgumentException.class,
                () -> ParserConfig.fromJson(new StringReader(invalid)));
    }
}
