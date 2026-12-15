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
        // 方案 §5.4：信号 A=0.6 × sender 1.0 × 时间窗 1.0，单信号进入「疑似」，叠加信号 B 后升级。
        assertEquals(0.6f, candidate.getConfidence(), 0.001f);
        assertEquals(RecallStatus.SUSPECTED, candidate.getStatus());
        assertEquals(RecallReason.NOTIFICATION_UPDATED, candidate.getReason());
        assertEquals("晚上吃啥", candidate.getPreviewText());
        assertEquals(List.of(RecallSignalType.NOTIFICATION_UPDATED), candidate.getSignals());
    }

    @Test
    void notificationUpdateThenRemovalAccumulatesToRecalled() {
        postMessage("张三", "发错了", BASE_TIME);
        RawNotification recall = recallNotification("张三", "张三撤回了一条消息", BASE_TIME + 5_000);
        List<RecallCandidate> first = engine.onNotificationPosted(recall,
                normalizer.normalize(recall).getMessages());
        assertEquals(RecallStatus.SUSPECTED, first.get(0).getStatus());

        List<RecallCandidate> upgraded = engine.onNotificationRemoved("wx-1", BASE_TIME + 8_000);

        assertEquals(1, upgraded.size());
        assertEquals(0.9f, upgraded.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.RECALLED, upgraded.get(0).getStatus());
        assertEquals(List.of(RecallSignalType.NOTIFICATION_UPDATED, RecallSignalType.NOTIFICATION_REMOVED),
                upgraded.get(0).getSignals());
        assertEquals("NOTIFICATION_UPDATED,NOTIFICATION_REMOVED",
                upgraded.get(0).getSignalsCsv());
    }

    @Test
    void anonymousRecallTextUsesSenderUnknownFactor() {
        postMessage("张三", "抱歉发错了", BASE_TIME);
        RawNotification recall = recallNotification("张三", "撤回了一条消息", BASE_TIME + 3_000);

        List<RecallCandidate> candidates = engine.onNotificationPosted(recall, normalizer.normalize(recall).getMessages());

        assertEquals(1, candidates.size());
        // 0.6 × 0.7 × 1.0 = 0.42（sender 未知系数 0.7），低于 0.5 只记录事件。
        assertEquals(0.42f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.WEAK, candidates.get(0).getStatus());
    }

    @Test
    void namedRecallTextOutsideWindowIsWeak() {
        postMessage("张三", "很早的消息", BASE_TIME);
        RawNotification recall = recallNotification("张三", "张三撤回了一条消息", BASE_TIME + 200_000);

        List<RecallCandidate> candidates = engine.onNotificationPosted(recall, normalizer.normalize(recall).getMessages());

        assertEquals(1, candidates.size());
        // 0.6 × 1.0 × 0.8 = 0.48，低于 0.5，仅事件。
        assertEquals(0.48f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.WEAK, candidates.get(0).getStatus());
    }

    @Test
    void removalAloneIsWeakSignal() {
        postMessage("张三", "在吗", BASE_TIME);

        List<RecallCandidate> candidates = engine.onNotificationRemoved("wx-1", BASE_TIME + 1_000);

        assertEquals(1, candidates.size());
        assertEquals(0.3f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.WEAK, candidates.get(0).getStatus());
        assertEquals(RecallReason.NOTIFICATION_REMOVED, candidates.get(0).getReason());
    }

    @Test
    void accessibilityRecallMatchesSenderAndWindow() {
        seed("家庭群", "张三", "明天见", BASE_TIME);

        List<RecallCandidate> candidates = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "家庭群", "张三撤回了一条消息", BASE_TIME + 2_000));

        assertEquals(1, candidates.size());
        assertEquals(0.6f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.SUSPECTED, candidates.get(0).getStatus());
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
        assertEquals(0.6f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.SUSPECTED, candidates.get(0).getStatus());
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
        assertEquals(0.6f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.SUSPECTED, candidates.get(0).getStatus());
        assertEquals("重启前的消息", candidates.get(0).getPreviewText());
    }

    @Test
    void adaptiveThresholdCanDowngradeRecalledToSuspected() {
        engine.setRecalledThreshold(0.95f);
        postMessage("张三", "发错了", BASE_TIME);
        RawNotification recall = recallNotification("张三", "张三撤回了一条消息", BASE_TIME + 5_000);
        engine.onNotificationPosted(recall, normalizer.normalize(recall).getMessages());
        List<RecallCandidate> upgraded = engine.onNotificationRemoved("wx-1", BASE_TIME + 6_000);

        assertEquals(1, upgraded.size());
        assertEquals(0.9f, upgraded.get(0).getConfidence(), 0.001f);
        assertEquals(RecallStatus.SUSPECTED, upgraded.get(0).getStatus());
    }

    @Test
    void syncSignalUsesSameWeightAsAccessibility() {
        seed("张三", "张三", "多设备同步测试", BASE_TIME);

        List<RecallCandidate> candidates = engine.onAccessibilitySignal(
                new RecallSignal(WECHAT, "张三", "张三撤回了一条消息", BASE_TIME + 1_000,
                        RecallSignalType.SYNC_TEXT));

        assertEquals(1, candidates.size());
        assertEquals(0.6f, candidates.get(0).getConfidence(), 0.001f);
        assertEquals(RecallReason.SYNC_TEXT, candidates.get(0).getReason());
        assertEquals(List.of(RecallSignalType.SYNC_TEXT), candidates.get(0).getSignals());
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
