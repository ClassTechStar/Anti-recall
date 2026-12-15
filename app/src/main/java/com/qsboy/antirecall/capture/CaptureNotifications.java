/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;

import com.qsboy.antirecall.R;
import com.qsboy.antirecall.core.recall.RecallCandidate;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.ui.MainActivity;

public final class CaptureNotifications {

    private static final String CHANNEL_ID = "capture_status";
    private static final String CHANNEL_RECALL_ID = "recall_alert";
    private static final int NOTIFICATION_ID = 1001;
    private static final int RECALL_NOTIFICATION_ID = 1002;
    public static final String EXTRA_TARGET_PAGE = "target_page";
    public static final int PAGE_RECALLS = 1;

    private CaptureNotifications() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = context.getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID,
                context.getString(R.string.channel_capture_status),
                NotificationManager.IMPORTANCE_LOW);
        channel.setDescription(context.getString(R.string.channel_capture_status_desc));
        manager.createNotificationChannel(channel);

        NotificationChannel recallChannel = new NotificationChannel(CHANNEL_RECALL_ID,
                context.getString(R.string.channel_recall_alert),
                NotificationManager.IMPORTANCE_HIGH);
        recallChannel.setDescription(context.getString(R.string.channel_recall_alert_desc));
        recallChannel.setShowBadge(true);
        manager.createNotificationChannel(recallChannel);
    }

    public static void postListenerLost(Context context) {
        if (!new SettingsRepository(context).isAlertsEnabled()) {
            return;
        }
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        if (!manager.areNotificationsEnabled()) {
            return;
        }
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pendingIntent = PendingIntent.getActivity(context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_shield)
                .setContentTitle(context.getString(R.string.alert_listener_lost_title))
                .setContentText(context.getString(R.string.alert_listener_lost_text))
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_LOW);
        try {
            manager.notify(NOTIFICATION_ID, builder.build());
        } catch (SecurityException ignored) {
            // 通知权限被系统收回时静默失败，设置页仍会显示权限状态。
        }
    }

    /**
     * 撤回提醒（方案 §4/§5.4）：高优先级、默认开启；锁屏隐藏正文，只展示会话与发送者。
     */
    public static void postRecall(Context context, RecallCandidate candidate) {
        if (candidate == null) {
            return;
        }
        SettingsRepository settings = new SettingsRepository(context);
        if (!settings.isRecallNotifyEnabled()) {
            return;
        }
        NotificationManagerCompat manager = NotificationManagerCompat.from(context);
        if (!manager.areNotificationsEnabled()) {
            return;
        }
        Intent intent = new Intent(context, MainActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        intent.putExtra(EXTRA_TARGET_PAGE, PAGE_RECALLS);
        PendingIntent pendingIntent = PendingIntent.getActivity(context, RECALL_NOTIFICATION_ID,
                intent, PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        String conversation = candidate.getConversationTitle() == null
                || candidate.getConversationTitle().trim().isEmpty()
                ? context.getString(R.string.conversation_untitled)
                : candidate.getConversationTitle();
        String sender = candidate.getSenderName() == null || candidate.getSenderName().trim().isEmpty()
                ? context.getString(R.string.message_sender_unknown) : candidate.getSenderName();
        NotificationCompat.Builder builder =
                new NotificationCompat.Builder(context, CHANNEL_RECALL_ID)
                        .setSmallIcon(R.drawable.ic_shield)
                        .setContentTitle(context.getString(R.string.recall_notify_title, conversation))
                        .setContentText(context.getString(R.string.recall_notify_text, sender))
                        .setContentIntent(pendingIntent)
                        .setAutoCancel(true)
                        .setPriority(NotificationCompat.PRIORITY_HIGH)
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                        .setCategory(NotificationCompat.CATEGORY_MESSAGE);
        try {
            manager.notify(RECALL_NOTIFICATION_ID, builder.build());
        } catch (SecurityException ignored) {
            // 用户关闭通知权限时静默失败。
        }
    }
}
