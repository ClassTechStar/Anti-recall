/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import androidx.test.core.app.ApplicationProvider;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.filters.SdkSuppress;

import com.qsboy.antirecall.capture.CaptureTargets;
import com.qsboy.antirecall.capture.NotificationSnapshot;
import com.qsboy.antirecall.capture.NotificationSnapshotFactory;
import com.qsboy.antirecall.backup.BackupManager;
import com.qsboy.antirecall.core.model.CaptureSource;
import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.RawNotification;
import com.qsboy.antirecall.core.model.SenderRef;
import com.qsboy.antirecall.core.parse.ConversationKeys;
import com.qsboy.antirecall.core.parse.NotificationNormalizer;
import com.qsboy.antirecall.core.parse.ParserRegistry;
import com.qsboy.antirecall.core.recall.RecallCandidate;
import com.qsboy.antirecall.core.recall.RecallReason;
import com.qsboy.antirecall.core.recall.RecallStatus;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.data.model.MediaRow;
import com.qsboy.antirecall.export.ExportManager;
import com.qsboy.antirecall.media.MediaStoreHelper;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/**
 * 真机/模拟器端到端验证：通知字段提取 -> 归一化 -> SQLCipher 入库 -> 撤回推断。
 */
@RunWith(AndroidJUnit4.class)
@SdkSuppress(minSdkVersion = 26)
public class CapturePipelineInstrumentedTest {

    private static final long BASE_TIME = 1_700_000_000_000L;
    private static final long TIMEOUT_MS = 8_000L;

    @Test
    public void capturesGroupMessagesAndMarksRecall() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        assertNotNull(repository);
        assertNotNull(app.getCoordinator());
        repository.clearAll();

        String tag = "test-" + System.nanoTime();
        NotificationSnapshot first = snapshot(context, tag, 10, groupNotification(context), BASE_TIME);
        assertEquals("家庭群", first.getRaw().getConversationTitle());
        assertEquals(2, first.getRaw().getMessages().size());

        app.getCoordinator().post(first);
        waitUntil(() -> repository.countMessages() == 2);

        // 同一通知重复推送不应重复入库（10 秒时间桶 + 唯一约束）。
        app.getCoordinator().post(snapshot(context, tag, 10, groupNotification(context), BASE_TIME + 1_000));
        Thread.sleep(800L);
        assertEquals(2, repository.countMessages());

        NotificationSnapshot recall = snapshot(context, tag, 10,
                recallNotification(context, "家庭群", "张三撤回了一条消息"), BASE_TIME + 5_000);
        app.getCoordinator().post(recall);
        waitUntil(() -> repository.countRecalls() == 1);

        assertTrue(repository.countMessages() >= 2);
        assertEquals(1, repository.countRecalls());

        File database = context.getDatabasePath("anti-recall.db");
        assertTrue(database.exists());
        byte[] header = new byte[16];
        try (FileInputStream input = new FileInputStream(database)) {
            assertEquals(16, input.read(header));
        }
        assertNotEquals("SQLite format 3\u0000",
                new String(header, StandardCharsets.ISO_8859_1));
    }

    @Test
    public void upgradesWeakRemovalSignalWhenStrongerSignalArrives() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        SettingsRepository settings = app.getSettings();
        assertNotNull(repository);
        repository.clearAll();
        settings.setRemovalSuspectsEnabled(true);
        try {
            long now = System.currentTimeMillis();
            String tag = "weak-" + System.nanoTime();
            NotificationSnapshot first = snapshot(context, tag, 11,
                    contentNotification(context, "王五", "在吗"), now);
            String dedupKey = normalize(first.getRaw()).getDedupKey();

            app.getCoordinator().post(first);
            waitUntil(() -> repository.countMessages() == 1);

            app.getCoordinator().onNotificationRemoved(first.getRaw().getKey());
            waitUntil(() -> repository.countRecalls() == 1);
            assertEquals("WEAK", repository.recallStatusForDedupKey(dedupKey));

            app.getCoordinator().accessibilityRecall(CaptureTargets.WECHAT, "王五撤回了一条消息");
            waitUntil(() -> "RECALLED".equals(repository.recallStatusForDedupKey(dedupKey)));
            assertEquals("RECALLED", repository.recallStatusForDedupKey(dedupKey));
        } finally {
            settings.setRemovalSuspectsEnabled(false);
        }
    }

    @Test
    public void databaseWritesStayWithinPerformanceBudget() {
        Context context = ApplicationProvider.getApplicationContext();
        MessageRepository repository = ((App) context).getRepository();
        assertNotNull(repository);
        repository.clearAll();
        try {
            String fingerprint = "perf-" + System.nanoTime();
            long[] timings = new long[100];
            for (int i = 0; i < timings.length; i++) {
                MsgEnvelope envelope = performanceEnvelope(fingerprint, i);
                long start = System.nanoTime();
                repository.insert(envelope);
                timings[i] = (System.nanoTime() - start) / 1_000_000L;
            }
            java.util.Arrays.sort(timings);
            long p95 = timings[(int) Math.ceil(timings.length * 0.95) - 1];
            assertTrue("P95=" + p95 + "ms exceeds 50ms", p95 < 50);
        } finally {
            repository.clearAll();
        }
    }

    private static MsgEnvelope performanceEnvelope(String fingerprint, int index) {
        String conversationTitle = "perf-conversation-" + fingerprint;
        String conversationKey = ConversationKeys.of(CaptureTargets.WECHAT, conversationTitle);
        String senderKey = ConversationKeys.senderKey(CaptureTargets.WECHAT, conversationKey, "perf");
        long timestamp = System.currentTimeMillis() + index;
        return MsgEnvelope.builder()
                .packageName(CaptureTargets.WECHAT)
                .notificationKey(fingerprint)
                .conversationKey(conversationKey)
                .conversationTitle(conversationTitle)
                .conversationType(ConversationType.PRIVATE)
                .sender(SenderRef.of(senderKey, "perf", null, false))
                .kind(MessageKind.TEXT)
                .text("message-" + index)
                .timestamp(timestamp)
                .capturedAt(timestamp)
                .source(CaptureSource.NOTIFICATION)
                .parserVersion("test")
                .build();
    }

    @Test
    public void onlyRecalledPersistsMessageAfterRecall() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        SettingsRepository settings = app.getSettings();
        assertNotNull(repository);
        repository.clearAll();
        settings.setOnlyRecalled(true);
        try {
            long now = System.currentTimeMillis();
            String tag = "only-" + System.nanoTime();
            app.getCoordinator().post(snapshot(context, tag, 12,
                    contentNotification(context, "赵六", "只存撤回测试"), now));
            Thread.sleep(800L);
            assertEquals(0, repository.countMessages());

            app.getCoordinator().post(snapshot(context, tag, 12,
                    contentNotification(context, "赵六", "赵六撤回了一条消息"), now + 2_000));
            waitUntil(() -> repository.countRecalls() == 1);
            assertEquals(1, repository.countMessages());
        } finally {
            settings.setOnlyRecalled(false);
            repository.clearAll();
        }
    }

    @Test
    public void encryptedBackupRoundTripAndExport() throws Exception {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        assertNotNull(repository);
        repository.clearAll();

        String fingerprint = "backup-" + System.nanoTime();
        MsgEnvelope envelope = performanceEnvelope(fingerprint, 0);
        long inserted = repository.insert(envelope);
        assertTrue(inserted > 0);
        Bitmap bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.BLUE);
        MediaStoreHelper.SavedMedia media = app.getMediaStore().saveBitmap(bitmap, "image/png");
        bitmap.recycle();
        assertNotNull(media);
        assertTrue(repository.attachMedia(inserted, media, "IMAGE", "IMPORT"));
        repository.applyRecall(new RecallCandidate(
                envelope.getDedupKey(), envelope.getPackageName(),
                envelope.getConversationKey(), envelope.getConversationTitle(),
                envelope.getSender().getName(), envelope.getText(), envelope.getTimestamp(),
                System.currentTimeMillis(), 1.0f,
                RecallReason.NOTIFICATION_UPDATED, RecallStatus.RECALLED));
        assertEquals(1, repository.search(fingerprint, "all", 10).size());

        ByteArrayOutputStream backupOutput = new ByteArrayOutputStream();
        BackupManager manager = new BackupManager(context, repository, app.getMediaStore());
        manager.backup(backupOutput, "pw-123456".toCharArray());
        assertTrue(backupOutput.size() > 100);

        repository.clearAll();
        int restored = manager.restore(new ByteArrayInputStream(backupOutput.toByteArray()),
                "pw-123456".toCharArray());
        assertTrue(restored >= 1);
        assertTrue(repository.countMessages() >= 1);
        assertEquals(1, repository.countRecalls());
        assertEquals(1, repository.mediaGalleryRows().size());
        assertTrue(new File(repository.mediaGalleryRows().get(0).localPath).isFile());

        ByteArrayOutputStream text = new ByteArrayOutputStream();
        ExportManager.export(repository, ExportManager.FORMAT_TXT, text);
        assertTrue(new String(text.toByteArray(), StandardCharsets.UTF_8)
                .contains("Anti-recall 导出"));

        ByteArrayOutputStream html = new ByteArrayOutputStream();
        ExportManager.export(repository, ExportManager.FORMAT_HTML, html);
        assertTrue(new String(html.toByteArray(), StandardCharsets.UTF_8).contains("<html"));

        ByteArrayOutputStream json = new ByteArrayOutputStream();
        ExportManager.export(repository, ExportManager.FORMAT_JSON, json);
        String jsonText = new String(json.toByteArray(), StandardCharsets.UTF_8);
        assertTrue(jsonText.contains("\"messages\""));
        assertTrue(jsonText.contains(fingerprint));

        try {
            manager.restore(new ByteArrayInputStream(backupOutput.toByteArray()),
                    "wrong-password".toCharArray());
            fail("wrong password should fail");
        } catch (SecurityException expected) {
            assertTrue(expected.getMessage() != null);
        }
    }

    @Test
    public void attachesPickedMediaAndListsGallery() {
        Context context = ApplicationProvider.getApplicationContext();
        App app = (App) context;
        MessageRepository repository = app.getRepository();
        assertNotNull(repository);
        repository.clearAll();

        MsgEnvelope envelope = performanceEnvelope("media-" + System.nanoTime(), 0);
        long messageId = repository.insert(envelope);
        assertTrue(messageId > 0);

        Bitmap bitmap = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(Color.RED);
        MediaStoreHelper.SavedMedia saved = app.getMediaStore().saveBitmap(bitmap, "image/png");
        bitmap.recycle();
        assertNotNull(saved);
        assertTrue(repository.attachMedia(messageId, saved, "IMAGE", "IMPORT"));

        java.util.List<MediaRow> gallery = repository.mediaGalleryRows();
        assertEquals(1, gallery.size());
        assertEquals(saved.getPath(), gallery.get(0).localPath);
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

    @SuppressWarnings("deprecation")
    private static Notification groupNotification(Context context) {
        Notification.MessagingStyle style = new Notification.MessagingStyle("我");
        style.setConversationTitle("家庭群");
        style.addMessage("晚上吃啥", BASE_TIME - 2_000, "张三");
        style.addMessage("火锅", BASE_TIME - 1_000, "李四");
        return new Notification.Builder(context, "test")
                .setSmallIcon(R.drawable.ic_shield)
                .setStyle(style)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .build();
    }

    private static Notification recallNotification(Context context, String title, String text) {
        return contentNotification(context, title, text);
    }

    private static Notification contentNotification(Context context, String title, String text) {
        return new Notification.Builder(context, "test")
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(title)
                .setContentText(text)
                .setCategory(Notification.CATEGORY_MESSAGE)
                .build();
    }

    private static MsgEnvelope normalize(RawNotification raw) throws Exception {
        NotificationNormalizer normalizer = new NotificationNormalizer(
                ParserRegistry.loadDefaults(), System::currentTimeMillis);
        return normalizer.normalize(raw).getMessages().get(0);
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
