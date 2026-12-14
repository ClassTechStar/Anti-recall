/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import android.app.Notification;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;
import android.os.Parcelable;
import android.service.notification.StatusBarNotification;

import com.qsboy.antirecall.core.model.RawMessage;
import com.qsboy.antirecall.core.model.RawNotification;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * StatusBarNotification -> 与 Android 解耦的 RawNotification。
 * 只提取字段，不做解析；解析规则全部在 :core 的版本化 parser 中。
 */
public final class NotificationSnapshotFactory {

    /** MessagingStyle message bundle 的字段名（Android 框架常量，API 24+ 稳定）。 */
    private static final String MSG_TEXT = "text";
    private static final String MSG_TIME = "time";
    private static final String MSG_SENDER = "sender";
    private static final String MSG_SENDER_PERSON = "sender_person";
    private static final String MSG_DATA_URI = "data_uri";
    private static final String MSG_MIME_TYPE = "mime_type";
    private static final String EXTRA_MESSAGES = "android.messages";
    private static final String EXTRA_CONVERSATION_TITLE = "android.conversationTitle";

    private static final Map<String, String> VERSION_CACHE = new ConcurrentHashMap<>();

    private NotificationSnapshotFactory() {
    }

    @SuppressWarnings("deprecation")
    public static NotificationSnapshot from(Context context, StatusBarNotification sbn) {
        Notification notification = sbn.getNotification();
        Bundle extras = notification.extras == null ? Bundle.EMPTY : notification.extras;

        RawNotification.Builder builder = RawNotification.builder()
                .packageName(sbn.getPackageName())
                .key(sbn.getKey())
                .id(sbn.getId())
                .tag(sbn.getTag())
                .postTime(sbn.getPostTime())
                .title(text(extras.getCharSequence(Notification.EXTRA_TITLE)))
                .text(text(extras.getCharSequence(Notification.EXTRA_TEXT)))
                .bigText(text(extras.getCharSequence(Notification.EXTRA_BIG_TEXT)))
                .subText(text(extras.getCharSequence(Notification.EXTRA_SUB_TEXT)))
                .conversationTitle(text(extras.getCharSequence(EXTRA_CONVERSATION_TITLE)))
                .category(notification.category)
                .groupSummary((notification.flags & Notification.FLAG_GROUP_SUMMARY) != 0)
                .groupConversation(extras.getBoolean("android.isGroupConversation", false))
                .ongoing(sbn.isOngoing())
                .targetAppVersion(appVersion(context, sbn.getPackageName()));

        Parcelable[] messages = extras.getParcelableArray(EXTRA_MESSAGES);
        int messageCount = 0;
        if (messages != null) {
            messageCount = messages.length;
            for (Parcelable parcelable : messages) {
                if (!(parcelable instanceof Bundle)) {
                    continue;
                }
                Bundle message = (Bundle) parcelable;
                String senderName = text(message.getCharSequence(MSG_SENDER));
                if (senderName.isEmpty() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    Parcelable person = message.getParcelable(MSG_SENDER_PERSON);
                    if (person instanceof android.app.Person) {
                        senderName = text(((android.app.Person) person).getName());
                    }
                }
                builder.addMessage(new RawMessage(
                        text(message.getCharSequence(MSG_TEXT)),
                        senderName,
                        message.getLong(MSG_TIME, 0L),
                        message.getString(MSG_DATA_URI),
                        message.getString(MSG_MIME_TYPE)));
            }
        }

        StringBuilder keys = new StringBuilder();
        for (String key : extras.keySet()) {
            if (keys.length() > 180) {
                break;
            }
            if (keys.length() > 0) {
                keys.append(',');
            }
            keys.append(key);
        }
        builder.putExtra("keys", keys.toString());
        builder.putExtra("messageCount", String.valueOf(messageCount));
        builder.putExtra("category", notification.category);

        Icon largeIcon = notification.getLargeIcon();
        return new NotificationSnapshot(builder.build(), largeIcon);
    }

    private static String appVersion(Context context, String packageName) {
        if (!CaptureTargets.isTarget(packageName)) {
            return null;
        }
        String cached = VERSION_CACHE.get(packageName);
        if (cached != null) {
            return cached;
        }
        try {
            PackageInfo info = context.getPackageManager().getPackageInfo(packageName, 0);
            String version = info.versionName == null ? "" : info.versionName;
            VERSION_CACHE.put(packageName, version);
            return version;
        } catch (Exception e) {
            return null;
        }
    }

    private static String text(CharSequence value) {
        return value == null ? "" : value.toString();
    }
}
