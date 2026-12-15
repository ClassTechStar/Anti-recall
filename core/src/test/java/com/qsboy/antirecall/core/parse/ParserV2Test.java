/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.EventType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;
import com.qsboy.antirecall.core.model.RawNotification;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParserV2Test {

    private static final String PACK_RULE = "{"
            + "\"ver\":12,\"pkg\":\"com.example.v2\",\"displayName\":\"V2\","
            + "\"appVer\":\"8.0.*\","
            + "\"senderSplit\":{\"sep\":[\":\",\"：\"],\"digitGuard\":true,"
            + "\"stripPrefix\":\"^\\\\[\\\\d+(条)?\\\\]\\\\s*\"},"
            + "\"groupRule\":{\"titleHints\":[\"群\",\"Group\"],\"senderNeTitle\":true},"
            + "\"recallText\":\"^(.{1,40})撤回了一条消息$\","
            + "\"kinds\":{\"redPacket\":\"\\\\[红包\\\\]\",\"image\":\"\\\\[图片\\\\]\",\"transfer\":\"转账\"},"
            + "\"mediaDirs\":{\"template\":\"Android/data/com.example.v2/cache/images\"}"
            + "}";

    private static final String STRICT_RULE = "{"
            + "\"ver\":2,\"pkg\":\"com.example.strict\",\"version\":\"2026.2\","
            + "\"requireSenderPrefix\":true,"
            + "\"senderSplit\":{\"sep\":[\":\",\"：\"],\"digitGuard\":true}"
            + "}";

    @Test
    void loadsCompactRulePackFormat() throws Exception {
        ParserConfig config = ParserConfig.fromJson(new StringReader(PACK_RULE));
        assertEquals("com.example.v2-12", config.getId());
        assertEquals("12", config.getVersion());
        assertEquals("8.0.*", config.getAppVerPattern());
        assertEquals("Android/data/com.example.v2/cache/images", config.getMediaDirTemplate());
        assertTrue(config.matchesAppVersion("8.0.50"));
        assertFalse(config.matchesAppVersion("8.1.0"));
        assertTrue(config.matchesAppVersion(null));

        assertEquals(MessageKind.RED_PACKET, config.inferKind("[红包]", null, null));
        assertEquals(MessageKind.IMAGE, config.inferKind("[图片]", null, null));
        assertEquals(MessageKind.TRANSFER, config.inferKind("给你转账 100", null, null));
        assertTrue(config.isRecallText("张三撤回了一条消息"));
        assertTrue(config.isGroupTitle("产品群"));
        assertTrue(config.isGroupBySender("张三", "李四"));
        assertFalse(config.isGroupBySender("张三", "张三"));
    }

    @Test
    void guardsNumericAndStripsCountPrefix() throws Exception {
        ParserConfig config = ParserConfig.fromJson(new StringReader(PACK_RULE));
        assertFalse(config.splitSender("12:30 开会").matched());
        assertFalse(config.splitSender("3:2 比分").matched());
        assertFalse(config.splitSender("12:30:45 日志").matched());

        SenderSplit split = config.splitSender("[3条] 张三: 你好");
        assertTrue(split.matched());
        assertEquals("张三", split.getSenderName());
        assertEquals("你好", split.getBody());
        assertEquals("你好", config.stripMessagePrefix("[3条] 你好"));
    }

    @Test
    void versionedRoutingFallsBackToDefaultWithLowerConfidence() throws Exception {
        String defaultRule = "{"
                + "\"version\":\"default\",\"pkg\":\"com.example.ver\","
                + "\"senderPrefixPattern\":\"^(.{1,24}):\\\\s*(.+)$\""
                + "}";
        ParserConfig versioned = ParserConfig.fromJson(new StringReader(PACK_RULE));
        // 使用同包名构造 default 与 8.0.* 两个规则。
        String samePkg = defaultRule.replace("com.example.ver", "com.example.v2");
        ParserConfig fallback = ParserConfig.fromJson(new StringReader(samePkg));
        ParserRegistry registry = ParserRegistry.of(List.of(fallback, versioned));

        ParserResolution matched = registry.resolve("com.example.v2", "8.0.50");
        assertTrue(matched.isVersionMatched());
        assertEquals("12", matched.getConfig().getVersion());

        ParserResolution unmatched = registry.resolve("com.example.v2", "9.1.0");
        assertTrue(unmatched.isSpecific());
        assertFalse(unmatched.isVersionMatched());
        assertEquals("default", unmatched.getConfig().getVersion());

        NotificationNormalizer normalizer = new NotificationNormalizer(registry,
                () -> 1_700_000_000_000L);
        RawNotification raw = RawNotification.builder()
                .packageName("com.example.v2").key("v-1").title("张三")
                .text("张三: 你好").postTime(1_700_000_000_000L)
                .category("msg").targetAppVersion("9.1.0").build();
        NormalizationResult result = normalizer.normalize(raw);
        assertEquals(1, result.getMessages().size());
        assertEquals(0.85f, result.getMessages().get(0).getConfidence(), 0.001f);
        assertTrue(result.getEvents().stream()
                .anyMatch(event -> event.getType() == EventType.RULE_FALLBACK));
    }

    @Test
    void strictRuleMissFallsBackToGenericFuzzyRule() throws Exception {
        ParserConfig strict = ParserConfig.fromJson(new StringReader(STRICT_RULE));
        ParserRegistry registry = ParserRegistry.of(List.of(strict));
        NotificationNormalizer normalizer = new NotificationNormalizer(registry,
                () -> 1_700_000_000_000L);

        RawNotification raw = RawNotification.builder()
                .packageName("com.example.strict").key("s-1").title("群聊")
                .text("没有发送者前缀的消息").postTime(1_700_000_000_000L)
                .category("msg").build();
        NormalizationResult result = normalizer.normalize(raw);

        assertEquals(1, result.getMessages().size());
        assertEquals("没有发送者前缀的消息", result.getMessages().get(0).getText());
        assertEquals(0.75f, result.getMessages().get(0).getConfidence(), 0.001f);
        assertTrue(result.isParserFallback());
        List<NormalizationEvent> events = result.getEvents();
        assertTrue(events.stream().anyMatch(event -> event.getType() == EventType.PARSER_MISS));
        assertTrue(events.stream().anyMatch(event -> event.getType() == EventType.RULE_FALLBACK));
    }

    @Test
    void rejectsMissingRequiredFieldsAndInvalidRegex() {
        assertThrows(IllegalArgumentException.class,
                () -> ParserConfig.fromJson(new StringReader("{\"version\":\"1\"}")));
        assertThrows(IllegalArgumentException.class,
                () -> ParserConfig.fromJson(new StringReader(
                        "{\"version\":\"1\",\"pkg\":\"x\",\"recallText\":\"(\"}")));
        assertThrows(IllegalArgumentException.class,
                () -> ParserConfig.fromJson(new StringReader(
                        "{\"version\":\"1\",\"pkg\":\"x\",\"kinds\":{\"image\":\"[\"}}")));
    }

    @Test
    void multilinePrivateMessageSplitsIntoMultipleEnvelopes() {
        ParserRegistry registry = com.qsboy.antirecall.core.TestFixtures.registry();
        NotificationNormalizer normalizer = new NotificationNormalizer(registry,
                () -> 1_700_000_000_000L);
        RawNotification raw = RawNotification.builder()
                .packageName("com.tencent.mm").key("m-1").title("张三")
                .text("第一行\n第二行\n\n第三行").postTime(1_700_000_000_000L)
                .category("msg").build();

        List<MsgEnvelope> messages = normalizer.normalize(raw).getMessages();

        assertEquals(3, messages.size());
        assertEquals("第一行", messages.get(0).getText());
        assertEquals("第二行", messages.get(1).getText());
        assertEquals("第三行", messages.get(2).getText());
        assertEquals(ConversationType.PRIVATE, messages.get(0).getConversationType());
    }
}
