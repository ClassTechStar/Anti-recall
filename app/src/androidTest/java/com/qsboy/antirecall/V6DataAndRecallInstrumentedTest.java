/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Notification;
import android.content.Context;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import com.qsboy.antirecall.capture.CaptureTargets;
import com.qsboy.antirecall.capture.NotificationSnapshot;
import com.qsboy.antirecall.capture.NotificationSnapshotFactory;
import com.qsboy.antirecall.core.model.CaptureSource;
import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.SenderRef;
import com.qsboy.antirecall.core.parse.ConversationKeys;
import com.qsboy.antirecall.core.rules.RulePack;
import com.qsboy.antirecall.core.rules.RulePackException;
import com.qsboy.antirecall.core.rules.RulePackSigner;
import com.qsboy.antirecall.data.MessageBatchWriter;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.RuleSetRepository;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.data.entity.MediaEntity;
import com.qsboy.antirecall.data.model.SearchRow;
import com.qsboy.antirecall.export.DiagnosticsExporter;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.security.KeyPair;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

/**
 * V6 数据层/规则包/撤回公式/批量写 端到端验证（模拟器 + SQLCipher）。
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 26)
public class V6DataAndRecallInstrumentedTest {

    private static final long TIMEOUT_MS = 8_000L;

    @Test
    public void ftsPinyinAndChineseSearchWork() {
        Context context = ApplicationProvider.getApplicationContext();
        MessageRepository repository = ((App) context).getRepository();
        assertNotNull(repository);
        repository.clearAll();
        try {
            MsgEnvelope envelope = envelope("搜索会话" + System.nanoTime(), "张三",
                    "今天晚上八点开会", System.currentTimeMillis(), MessageKind.TEXT);
            assertTrue(repository.insert(envelope) > 0);

            assertFalse(repository.search("zs", "all", 20).isEmpty());
            assertFalse(repository.search("zhangsan", "all", 20).isEmpty());
            assertFalse(repository.search("今天晚上", "all", 20).isEmpty());
            List<SearchRow> rows = repository.search("开会", "all", 20);
            assertFalse(rows.isEmpty());
            assertEquals("今天晚上八点开会", rows.get(0).text);
            assertTrue(repository.search("不存在的关键词xyz", "all", 20).isEmpty());
        } finally {
            repository.clearAll();
        }
    }

    @Test
    public void batchWriterFlushesByTimerAndSize() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        MessageRepository repository = ((App) context).getRepository();
        assertNotNull(repository);
        repository.clearAll();
        MessageBatchWriter writer = new MessageBatchWriter(repository);
        try {
            String conv = "批量会话" + System.nanoTime();
            long now = System.currentTimeMillis();
            writer.enqueue(envelope(conv, "甲", "第一条批量消息", now, MessageKind.TEXT));
            writer.enqueue(envelope(conv, "甲", "第二条批量消息", now + 1, MessageKind.TEXT));
            assertEquals(2, writer.pendingCount());
            writer.flushNow();
            assertEquals(0, writer.pendingCount());
            assertEquals(2, repository.countMessages());

            List<MsgEnvelope> batch = new ArrayList<>();
            for (int i = 0; i < MessageBatchWriter.BATCH_SIZE; i++) {
                batch.add(envelope(conv, "乙", "阈值批量消息-" + i, now + 100 + i,
                        MessageKind.TEXT));
            }
            for (MsgEnvelope message : batch) {
                writer.enqueue(message);
            }
            // 达到 50 条立即落库，无需等待 500ms 定时器。
            assertEquals(0, writer.pendingCount());
            assertEquals(2 + MessageBatchWriter.BATCH_SIZE, repository.countMessages());
        } finally {
            writer.close();
            repository.clearAll();
        }
    }

    @Test
    public void recallSignalsAccumulateAndFalsePositiveRaisesThreshold() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        SettingsRepository settings = app.getSettings();
        assertNotNull(repository);
        assertNotNull(settings);
        repository.clearAll();
        settings.resetRecallFeedback();
        settings.setOnlyRecalled(false);
        app.getCoordinator().refreshRecallThreshold();
        try {
            long now = System.currentTimeMillis();
            String tag = "v6-recall-" + System.nanoTime();
            NotificationSnapshot first = snapshot(context, tag, 31,
                    contentNotification(context, "王小明", "这条消息稍后撤回"), now);
            String dedupKey = normalizeDedupKey(first);
            app.getCoordinator().post(first);
            waitUntil(() -> repository.countMessages() == 1);

            NotificationSnapshot recall = snapshot(context, tag, 31,
                    contentNotification(context, "王小明", "王小明撤回了一条消息"), now + 1_000);
            app.getCoordinator().post(recall);
            waitUntil(() -> repository.countRecalls() == 1);
            assertEquals("SUSPECTED", repository.recallStatusForDedupKey(dedupKey));
            assertEquals(0.6f, repository.recallConfidenceForDedupKey(dedupKey), 0.01f);

            // 信号 B：撤回通知仍在通知栏，随后被移除 → A+B=0.9 升级为已撤回。
            app.getCoordinator().onNotificationRemoved(first.getRaw().getKey());
            waitUntil(() -> "RECALLED".equals(repository.recallStatusForDedupKey(dedupKey)));
            assertEquals(0.9f, repository.recallConfidenceForDedupKey(dedupKey), 0.01f);
            String signals = repository.recallSignalsForDedupKey(dedupKey);
            assertNotNull(signals);
            assertTrue(signals.contains("NOTIFICATION_UPDATED"));
            assertTrue(signals.contains("NOTIFICATION_REMOVED"));

            while (settings.getRecallDecided() < 20) {
                settings.recordRecallDecision();
            }
            assertEquals(0.8f, settings.getRecallThreshold(), 0.001f);
            assertTrue(repository.markRecallFalsePositive(dedupKey));
            assertEquals("FALSE_POSITIVE", repository.recallStatusForDedupKey(dedupKey));
            assertEquals(0.85f, settings.getRecallThreshold(), 0.001f);
            app.getCoordinator().refreshRecallThreshold();
        } finally {
            settings.resetRecallFeedback();
            app.getCoordinator().refreshRecallThreshold();
            repository.clearAll();
        }
    }

    @Test
    public void signedRulePackImportRollbackAndVersionGuard() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        RuleSetRepository ruleSetRepository = app.getRuleSetRepository();
        assertNotNull(ruleSetRepository);
        ruleSetRepository.reset();
        ruleSetRepository.ensureBuiltin();
        KeyPair keyPair = RulePackSigner.generateKeyPair();
        String payload = "[{\"ver\":12,\"pkg\":\"com.tencent.mm\","
                + "\"displayName\":\"微信\","
                + "\"senderSplit\":{\"sep\":[\":\",\"：\"],\"digitGuard\":true},"
                + "\"recallText\":\"^(.{1,40})撤回了一条消息$\"}]";
        try {
            byte[] v2 = RulePackSigner.sign(2, payload, keyPair.getPrivate(), "test-key", 1L);
            RulePack imported = ruleSetRepository.importSignedPack(v2, keyPair.getPublic());
            assertEquals("2", imported.getVersionString());
            assertEquals("2", ruleSetRepository.active().ver);
            assertEquals(RuleSetRepository.SOURCE_REMOTE, ruleSetRepository.active().source);
            assertFalse(ruleSetRepository.activeConfigs().isEmpty());
            assertEquals("12", ruleSetRepository.activeConfigs().get(0).getVersion());

            try {
                ruleSetRepository.importSignedPack(v2, keyPair.getPublic());
                fail("same version should be rejected");
            } catch (RulePackException expected) {
                assertTrue(expected.getMessage().contains("greater"));
            }

            byte[] v3 = RulePackSigner.sign(3, payload, keyPair.getPrivate(), "test-key", 2L);
            ruleSetRepository.importSignedPack(v3, keyPair.getPublic());
            assertEquals("3", ruleSetRepository.active().ver);
            assertEquals("2", ruleSetRepository.active().rollbackTo);

            assertEquals("2", ruleSetRepository.rollback());
            assertEquals("2", ruleSetRepository.active().ver);
            assertEquals(RuleSetRepository.BUILTIN_VER, ruleSetRepository.rollback());
            assertEquals(RuleSetRepository.BUILTIN_VER, ruleSetRepository.active().ver);
            assertTrue(ruleSetRepository.activeConfigs().isEmpty());
        } finally {
            ruleSetRepository.reset();
            ruleSetRepository.ensureBuiltin();
            if (app.getCoordinator() != null) {
                app.getCoordinator().reloadRules();
            }
        }
    }

    @Test
    public void mediaMissingStatePersistedAndDetailQueryExposesIt() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        SettingsRepository settings = app.getSettings();
        assertNotNull(repository);
        repository.clearAll();
        boolean mediaScan = settings.isMediaScanEnabled();
        settings.setMediaScanEnabled(false);
        try {
            long now = System.currentTimeMillis();
            String tag = "v6-media-" + System.nanoTime();
            app.getCoordinator().post(snapshot(context, tag, 32,
                    contentNotification(context, "图片测试人", "[图片]"), now));
            waitUntil(() -> repository.countMessages() == 1);

            boolean foundMissing = false;
            for (MediaEntity media : repository.allMedia()) {
                if ("IMAGE".equals(media.kind) && "MISSING".equals(media.state)) {
                    assertEquals("", media.localPath);
                    foundMissing = true;
                }
            }
            assertTrue("media MISSING state should be persisted", foundMissing);
            assertEquals(0, repository.mediaGalleryRows().size());
        } finally {
            settings.setMediaScanEnabled(mediaScan);
            repository.clearAll();
        }
    }

    @Test
    public void diagnosticsExportContainsNoConversationTitle() {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        assertNotNull(repository);
        repository.clearAll();
        try {
            String secretTitle = " secret-conversation-" + System.nanoTime();
            repository.insert(envelope(secretTitle, "联系人", "敏感正文内容", System.currentTimeMillis(),
                    MessageKind.TEXT));
            String json = DiagnosticsExporter.build(context, repository,
                    app.getRuleSetRepository(), app.getSettings());
            assertTrue(json.contains("anti-recall-diagnostics/1"));
            assertTrue(json.contains("\"recallThreshold\""));
            assertFalse(json.contains(secretTitle));
            assertFalse(json.contains("敏感正文内容"));
        } finally {
            repository.clearAll();
        }
    }

    private static String normalizeDedupKey(NotificationSnapshot snapshot) throws Exception {
        com.qsboy.antirecall.core.parse.NotificationNormalizer normalizer =
                new com.qsboy.antirecall.core.parse.NotificationNormalizer(
                        com.qsboy.antirecall.core.parse.ParserRegistry.loadDefaults(),
                        System::currentTimeMillis);
        return normalizer.normalize(snapshot.getRaw()).getMessages().get(0).getDedupKey();
    }

    private static MsgEnvelope envelope(String conversationTitle, String senderName, String text,
                                        long timestamp, MessageKind kind) {
        String conversationKey = ConversationKeys.of(CaptureTargets.WECHAT, conversationTitle);
        String senderKey = ConversationKeys.senderKey(CaptureTargets.WECHAT, conversationKey,
                senderName);
        return MsgEnvelope.builder()
                .packageName(CaptureTargets.WECHAT)
                .notificationKey("v6-" + timestamp)
                .conversationKey(conversationKey)
                .conversationTitle(conversationTitle)
                .conversationType(ConversationType.PRIVATE)
                .sender(SenderRef.of(senderKey, senderName, null, false))
                .kind(kind)
                .text(text)
                .timestamp(timestamp)
                .capturedAt(timestamp)
                .source(CaptureSource.NOTIFICATION)
                .parserVersion("2026.1")
                .build();
    }

    private static NotificationSnapshot snapshot(Context context, String tag, int id,
                                                 Notification notification, long postTime) {
        StatusBarNotification sbn = new StatusBarNotification(
                CaptureTargets.WECHAT,
                CaptureTargets.WECHAT,
                id,
                tag,
                Process.myUid(),
                0,
                0,
                notification,
                Process.myUserHandle(),
                postTime);
        return NotificationSnapshotFactory.from(context, sbn);
    }

    private static Notification contentNotification(Context context, String title, String text) {
        return new Notification.Builder(context, "test")
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .build();
    }

    private static void waitUntil(BooleanSupplier condition) throws InterruptedException {
        long deadline = System.currentTimeMillis() + TIMEOUT_MS;
        while (System.currentTimeMillis() < deadline) {
            if (condition.getAsBoolean()) {
                return;
            }
            Thread.sleep(100L);
        }
        fail("condition not met within " + TIMEOUT_MS + "ms");
    }
}
