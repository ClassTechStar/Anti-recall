/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

import com.qsboy.antirecall.core.TestFixtures;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.RawNotification;
import com.qsboy.antirecall.core.parse.NotificationNormalizer;
import com.qsboy.antirecall.core.parse.ParserRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.qsboy.antirecall.core.TestFixtures.BASE_TIME;
import static com.qsboy.antirecall.core.TestFixtures.WECHAT;
import static com.qsboy.antirecall.core.TestFixtures.envelope;
import static com.qsboy.antirecall.core.TestFixtures.message;
import static com.qsboy.antirecall.core.TestFixtures.notification;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RecallInferenceEngineTest {

    private ParserRegistry registry;
    private NotificationNormalizer normalizer;
    private RecallInferenceEngine engine;

    @BeforeEach
    void setUp() {
        registry = TestFixtures.registry();
        normalizer = new NotificationNormalizer(registry, () -> BASE_TIME);
        engine = new RecallInferenceEngine(registry, RecallConfig.defaults(), () -> BASE_TIME);
    }

    @Test
    void detectsRecallWhenNotificationIsReplaced() {
        postMessage("张三", "晚上吃啥", BASE_TIME);
        RawNotification recall = recallNotification("张三", "张三撤回了一条消息", BASE_TIME + 5_000);

        List<RecallCandidate> candidates = engine.onNotificationPosted(recall, normalizer.normalize(recall).getMessages());

        assertEquals(1, candidates.size());
        RecallCandidate candidate = candidates.get(0);
        assertEquals(1.0f, candidate.getConfidence(), 0.001f);
        assertEquals(RecallStatus.RECALLED, candidate.getStatus());
        assertEquals(RecallReason.NOTIFICATION_UPDATED, candidate.getReason());
        assertEquals("晚上吃啥", candidate.getPreviewText());
    }

    @Test
    void textOnlyRecallStillReachesRecalledThreshold() {
        postMessage("张三", "抱歉发错了", BASE_TIME);
        RawNotification recall = recallNotification("张三", "撤回了一条消息", BASE_TIME + 3_000);

        List<RecallCandidate> candidates = engine.onNotificationPosted(recall, normalizer.normalize(recall).getMessages());

        assertEquals(1, candidates.size());
        assertEquals(0.8f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.RECALLED, candidates.get(0).getStatus());
    }

    @Test
    void textOnlyRecallOutsideWindowIsSuspected() {
        postMessage("张三", "很早的消息", BASE_TIME);
        RawNotification recall = recallNotification("张三", "撤回了一条消息", BASE_TIME + 200_000);

        List<RecallCandidate> candidates = engine.onNotificationPosted(recall, normalizer.normalize(recall).getMessages());

        assertEquals(1, candidates.size());
        assertEquals(0.6f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.SUSPECTED, candidates.get(0).getStatus());
    }

    @Test
    void removalAloneIsWeakSignal() {
        postMessage("张三", "在吗", BASE_TIME);

        List<RecallCandidate> candidates = engine.onNotificationRemoved("wx-1", BASE_TIME + 1_000);

        assertEquals(1, candidates.size());
        assertEquals(0.2f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.WEAK, candidates.get(0).getStatus());
        assertEquals(RecallReason.NOTIFICATION_REMOVED, candidates.get(0).getReason());
    }

    @Test
    void accessibilityRecallMatchesSenderAndWindow() {
        seed("家庭群", "张三", "明天见", BASE_TIME);

        List<RecallCandidate> candidates = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "家庭群", "张三撤回了一条消息", BASE_TIME + 2_000));

        assertEquals(1, candidates.size());
        assertEquals(1.0f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallReason.ACCESSIBILITY_TEXT, candidates.get(0).getReason());
    }

    @Test
    void accessibilityRecallIgnoresMismatchedSender() {
        seed("家庭群", "张三", "明天见", BASE_TIME);

        List<RecallCandidate> candidates = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "家庭群", "李四撤回了一条消息", BASE_TIME + 2_000));

        assertTrue(candidates.isEmpty());
    }

    @Test
    void selfRecallMatchesSelfMessage() {
        MsgEnvelope self = envelope(WECHAT, "张三", "我", true, "我发的消息", BASE_TIME);
        engine.onNotificationPosted(
                notification("self-1", "张三", "我发的消息", BASE_TIME).build(),
                List.of(self));

        List<RecallCandidate> candidates = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "张三", "你撤回了一条消息", BASE_TIME + 1_000));

        assertEquals(1, candidates.size());
        assertEquals(RecallStatus.RECALLED, candidates.get(0).getStatus());
    }

    @Test
    void repeatedRecallSignalIsDeduplicated() {
        postMessage("张三", "重复测试", BASE_TIME);

        List<RecallCandidate> first = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "张三", "张三撤回了一条消息", BASE_TIME + 1_000));
        List<RecallCandidate> second = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "张三", "张三撤回了一条消息", BASE_TIME + 2_000));

        assertEquals(1, first.size());
        assertTrue(second.isEmpty());
    }

    @Test
    void removalWindowUsesNotificationPostTimeNotOriginalMessageTime() {
        MsgEnvelope old = envelope(WECHAT, "张三", "张三", false,
                "一小时前的消息", BASE_TIME - 3_600_000L);
        engine.onNotificationPosted(
                notification("wx-old", "张三", "一小时前的消息", BASE_TIME).build(),
                List.of(old));

        List<RecallCandidate> candidates = engine.onNotificationRemoved("wx-old", BASE_TIME + 1_000L);

        assertEquals(1, candidates.size());
        assertEquals(RecallStatus.WEAK, candidates.get(0).getStatus());
    }

    @Test
    void weakRemovalSignalCanBeUpgradedByStrongerSignal() {
        MsgEnvelope message = envelope(WECHAT, "张三", "张三", false, "升级测试", BASE_TIME);
        engine.onNotificationPosted(
                notification("wx-upgrade", "张三", "升级测试", BASE_TIME).build(),
                List.of(message));

        List<RecallCandidate> weak = engine.onNotificationRemoved("wx-upgrade", BASE_TIME + 1_000);
        assertEquals(1, weak.size());
        assertEquals(RecallStatus.WEAK, weak.get(0).getStatus());

        List<RecallCandidate> strong = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "张三", "张三撤回了一条消息", BASE_TIME + 2_000));

        assertEquals(1, strong.size());
        assertEquals(RecallStatus.RECALLED, strong.get(0).getStatus());
    }

    @Test
    void recallNoticeCanMatchSeededRecentMessagesAfterRestart() {
        engine.seedRecentMessages(List.of(
                envelope(WECHAT, "张三", "张三", false, "重启前的消息", BASE_TIME)));

        RawNotification recall = notification("new-key", "张三", "张三撤回了一条消息", BASE_TIME + 1_000)
                .build();
        List<RecallCandidate> candidates = engine.onNotificationPosted(recall, List.of());

        assertEquals(1, candidates.size());
        assertEquals(RecallStatus.RECALLED, candidates.get(0).getStatus());
        assertEquals("重启前的消息", candidates.get(0).getPreviewText());
    }

    @Test
    void exposesLatestConversationTitleForAccessibility() {
        seed("家庭群", "张三", "明天见", BASE_TIME);

        assertEquals("家庭群", engine.latestConversationTitle(WECHAT));
        assertTrue(engine.latestConversationTitle("com.tencent.mobileqq") == null);
    }

    private void postMessage(String sender, String text, long time) {
        RawNotification raw = notification("wx-1", sender, text, time)
                .addMessage(message(sender, text, time))
                .build();
        List<MsgEnvelope> messages = normalizer.normalize(raw).getMessages();
        engine.onNotificationPosted(raw, messages);
    }

    private void seed(String conversationTitle, String sender, String text, long time) {
        MsgEnvelope message = envelope(WECHAT, conversationTitle, sender, false, text, time);
        engine.seedRecentMessages(List.of(message));
    }

    private RawNotification recallNotification(String title, String text, long time) {
        return notification("wx-1", title, text, time).build();
    }
}
