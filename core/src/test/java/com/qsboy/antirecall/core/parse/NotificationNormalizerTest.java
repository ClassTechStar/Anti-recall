/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.TestFixtures;
import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.EventType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;
import com.qsboy.antirecall.core.model.RawMessage;
import com.qsboy.antirecall.core.model.RawNotification;
import com.qsboy.antirecall.core.time.Clock;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.qsboy.antirecall.core.TestFixtures.BASE_TIME;
import static com.qsboy.antirecall.core.TestFixtures.QQ;
import static com.qsboy.antirecall.core.TestFixtures.WECHAT;
import static com.qsboy.antirecall.core.TestFixtures.message;
import static com.qsboy.antirecall.core.TestFixtures.notification;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationNormalizerTest {

    private static ParserRegistry registry;
    private static NotificationNormalizer normalizer;

    @BeforeAll
    static void setUp() {
        registry = TestFixtures.registry();
        normalizer = new NotificationNormalizer(registry, () -> BASE_TIME);
    }

    @Test
    void parsesPrivateMessagingStyleWithoutSplittingColon() {
        RawNotification raw = notification("wx-1", "张三", "[图片]", BASE_TIME)
                .addMessage(message("张三", "晚上 8:30 见", BASE_TIME - 1000))
                .build();

        NormalizationResult result = normalizer.normalize(raw);

        assertEquals(1, result.getMessages().size());
        MsgEnvelope envelope = result.getMessages().get(0);
        assertEquals("张三", envelope.getSender().getName());
        assertEquals("晚上 8:30 见", envelope.getText());
        assertEquals(ConversationType.PRIVATE, envelope.getConversationType());
        // 方案 §5.3：原始时间 postTime 优先，MessagingStyle 时间单独保存在 messageTimestamp。
        assertEquals(BASE_TIME, envelope.getTimestamp());
        assertEquals(BASE_TIME, envelope.getPostTime());
        assertEquals(BASE_TIME - 1000, envelope.getMessageTimestamp());
        assertEquals(MessageKind.TEXT, envelope.getKind());
        assertFalse(result.isRecallNotice());
    }

    @Test
    void parsesGroupMessagingStyleAndKeepsDistinctSenders() {
        RawNotification raw = notification("wx-group", "家庭群(3)", "大家好", BASE_TIME)
                .addMessage(message("张三", "大家好", BASE_TIME - 2000))
                .addMessage(message("李四", "晚上吃啥", BASE_TIME - 1000))
                .build();

        NormalizationResult result = normalizer.normalize(raw);

        assertEquals(2, result.getMessages().size());
        MsgEnvelope first = result.getMessages().get(0);
        assertEquals("家庭群", first.getConversationTitle());
        assertEquals(ConversationType.GROUP, first.getConversationType());
        assertEquals("张三", first.getSender().getName());
        assertEquals("李四", result.getMessages().get(1).getSender().getName());
        assertNotEquals(first.getSender().getKey(), result.getMessages().get(1).getSender().getKey());
    }

    @Test
    void fallsBackToSenderPrefixWithoutBreakingClockText() {
        RawNotification group = notification("qq-group", "家庭群", "张三: 大家好", BASE_TIME).build();
        NormalizationResult groupResult = normalizer.normalize(group);
        assertEquals(1, groupResult.getMessages().size());
        assertEquals("张三", groupResult.getMessages().get(0).getSender().getName());
        assertEquals("大家好", groupResult.getMessages().get(0).getText());
        assertEquals(ConversationType.GROUP, groupResult.getMessages().get(0).getConversationType());

        RawNotification clock = notification("wx-clock", "张三", "12:30 开会", BASE_TIME).build();
        NormalizationResult clockResult = normalizer.normalize(clock);
        assertEquals("张三", clockResult.getMessages().get(0).getSender().getName());
        assertEquals("12:30 开会", clockResult.getMessages().get(0).getText());
        assertEquals(ConversationType.PRIVATE, clockResult.getMessages().get(0).getConversationType());
    }

    @Test
    void turnsHiddenPlaceholderIntoEventInsteadOfText() {
        RawNotification raw = notification("wx-hidden", "张三", "你收到了一条消息", BASE_TIME).build();

        NormalizationResult result = normalizer.normalize(raw);

        assertTrue(result.getMessages().isEmpty());
        assertEquals(1, result.getEvents().size());
        NormalizationEvent event = result.getEvents().get(0);
        assertEquals(EventType.HIDDEN_CONTENT, event.getType());
    }

    @Test
    void skipsGroupSummaryCompletely() {
        RawNotification raw = notification("wx-summary", "微信", "3条新消息", BASE_TIME)
                .groupSummary(true)
                .build();

        NormalizationResult result = normalizer.normalize(raw);

        assertTrue(result.getMessages().isEmpty());
        assertTrue(result.isGroupSummaryIgnored());
        assertTrue(result.getEvents().isEmpty());
    }

    @Test
    void ignoresNonMessageCategories() {
        RawNotification raw = notification("sys-1", "系统", "升级提醒", BASE_TIME)
                .category("system")
                .build();

        NormalizationResult result = normalizer.normalize(raw);

        assertTrue(result.getMessages().isEmpty());
        assertTrue(result.isCategoryIgnored());
        assertEquals(EventType.CATEGORY_IGNORED, result.getEvents().get(0).getType());
    }

    @Test
    void dedupKeyIsStableInsideTenSecondBucket() {
        RawNotification first = notification("wx-2", "张三", "晚安", BASE_TIME).build();
        RawNotification sameBucket = notification("wx-2", "张三", "晚安", BASE_TIME + 9_000).build();
        RawNotification nextBucket = notification("wx-2", "张三", "晚安", BASE_TIME + 10_000).build();

        String key1 = normalizer.normalize(first).getMessages().get(0).getDedupKey();
        String key2 = normalizer.normalize(sameBucket).getMessages().get(0).getDedupKey();
        String key3 = normalizer.normalize(nextBucket).getMessages().get(0).getDedupKey();

        assertEquals(key1, key2);
        assertNotEquals(key1, key3);
    }

    @Test
    void infersMediaKindFromPlaceholder() {
        RawNotification raw = notification("wx-3", "张三", "[图片]", BASE_TIME).build();

        MsgEnvelope envelope = normalizer.normalize(raw).getMessages().get(0);

        assertEquals(MessageKind.IMAGE, envelope.getKind());
    }

    @Test
    void marksRecallNoticeAndDoesNotStoreItAsMessage() {
        RawNotification raw = notification("wx-4", "张三", "张三撤回了一条消息", BASE_TIME).build();

        NormalizationResult result = normalizer.normalize(raw);

        assertTrue(result.isRecallNotice());
        assertTrue(result.getMessages().isEmpty());
    }

    @Test
    void emitsParserFallbackEventForUnknownPackage() {
        RawNotification raw = RawNotification.builder()
                .packageName("com.example.chat")
                .key("x-1")
                .title("产品群")
                .text("小王: 收到")
                .postTime(BASE_TIME)
                .build();

        NormalizationResult result = normalizer.normalize(raw);

        assertEquals(1, result.getMessages().size());
        assertTrue(result.isParserFallback());
        assertEquals(EventType.PARSER_FALLBACK, result.getEvents().get(0).getType());
    }

    @Test
    void extractsDataUriAndMimeFromMessagingStyle() {
        RawMessage image = new RawMessage("", "张三", BASE_TIME, "content://media/1", "image/jpeg");
        RawNotification raw = notification("wx-5", "张三", "[图片]", BASE_TIME)
                .addMessage(image)
                .build();

        MsgEnvelope envelope = normalizer.normalize(raw).getMessages().get(0);

        assertEquals(MessageKind.IMAGE, envelope.getKind());
        assertEquals("content://media/1", envelope.getMediaRef());
        assertEquals("image/jpeg", envelope.getMediaMime());
    }

    @Test
    void senderPrefixWorksAcrossMultilineBody() {
        RawNotification raw = notification("qq-multi", "家庭群", "张三: 第一行\n第二行", BASE_TIME).build();

        NormalizationResult result = normalizer.normalize(raw);

        // 方案 §6：多行按行拆成多条消息，并继承发送者前缀。
        assertEquals(2, result.getMessages().size());
        assertEquals("张三", result.getMessages().get(0).getSender().getName());
        assertEquals("第一行", result.getMessages().get(0).getText());
        assertEquals("张三", result.getMessages().get(1).getSender().getName());
        assertEquals("第二行", result.getMessages().get(1).getText());
    }

    @Test
    void honorsAndroidGroupConversationFlagForSingleSenderGroup() {
        RawNotification raw = notification("wx-group-flag", "项目群", "收到", BASE_TIME)
                .groupConversation(true)
                .addMessage(message("张三", "收到", BASE_TIME))
                .build();

        NormalizationResult result = normalizer.normalize(raw);

        assertEquals(1, result.getMessages().size());
        assertEquals(ConversationType.GROUP, result.getMessages().get(0).getConversationType());
    }

    @Test
    void resolvesQqAndTimConfigs() {
        assertNotNull(registry.resolve(QQ));
        assertNotNull(registry.resolve("com.tencent.tim"));
        assertTrue(registry.hasSpecificConfig(WECHAT));
        assertFalse(registry.hasSpecificConfig("com.example.chat"));
    }

    @Test
    void splitsBracketCountPrefixAndGuardsNumericSender() {
        RawNotification wrapped = notification("wx-bracket", "家庭群(5)", "[2条] 张三: 大家好", BASE_TIME)
                .build();
        MsgEnvelope envelope = normalizer.normalize(wrapped).getMessages().get(0);
        assertEquals("张三", envelope.getSender().getName());
        assertEquals("大家好", envelope.getText());

        RawNotification score = notification("wx-score", "家庭群", "3:2 比分", BASE_TIME).build();
        MsgEnvelope scoreEnvelope = normalizer.normalize(score).getMessages().get(0);
        assertEquals("3:2 比分", scoreEnvelope.getText());
        assertEquals("家庭群", scoreEnvelope.getSender().getName());
    }

    @Test
    void groupTitleHintsClassifyGroupWithoutMemberSuffix() {
        RawNotification raw = notification("wx-hint", "项目群", "张三: 大家好", BASE_TIME).build();
        MsgEnvelope envelope = normalizer.normalize(raw).getMessages().get(0);
        assertEquals(ConversationType.GROUP, envelope.getConversationType());
    }

    @Test
    void selfPrefixInPrivateChatDoesNotBecomeGroup() {
        RawNotification raw = notification("wx-self", "张三", "我: 好的", BASE_TIME).build();
        MsgEnvelope envelope = normalizer.normalize(raw).getMessages().get(0);
        assertEquals(ConversationType.PRIVATE, envelope.getConversationType());
        assertEquals("我", envelope.getSender().getName());
        assertEquals("好的", envelope.getText());
    }
}
