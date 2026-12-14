/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.qsboy.antirecall.core.filter.FilterSettings;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

public final class SettingsRepository {

    private static final String PREFS = "settings";

    private static final String KEY_CAPTURE_ENABLED = "capture_enabled";
    private static final String KEY_IGNORE_SELF = "ignore_self";
    private static final String KEY_IGNORE_GROUP_SYSTEM = "ignore_group_system";
    private static final String KEY_MEDIA_CAPTURE = "media_capture";
    private static final String KEY_RETENTION_DAYS = "retention_days";
    private static final String KEY_ALERTS = "alerts_enabled";
    private static final String KEY_REMOVAL_SUSPECTS = "removal_suspects";
    private static final String KEY_IGNORED_CONVERSATIONS = "ignored_conversations";
    private static final String KEY_IGNORED_SENDERS = "ignored_senders";
    private static final String KEY_NOTIFICATION_PERMISSION_ASKED = "notification_permission_asked";
    private static final String KEY_MEDIA_SCAN_ENABLED = "media_scan_enabled";
    private static final String KEY_ONLY_RECALLED = "only_recalled";
    private static final String KEY_MAX_MEDIA_BYTES = "max_media_bytes";
    private static final String KEY_THEME_MODE = "theme_mode";

    public static final int DEFAULT_RETENTION_DAYS = 90;
    public static final long DEFAULT_MAX_MEDIA_BYTES = 1024L * 1024 * 1024;
    public static final int THEME_FOLLOW_SYSTEM = -1;

    private final SharedPreferences preferences;

    public SettingsRepository(Context context) {
        this.preferences = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public boolean isCaptureEnabled() {
        return preferences.getBoolean(KEY_CAPTURE_ENABLED, true);
    }

    public void setCaptureEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_CAPTURE_ENABLED, enabled).apply();
    }

    public boolean isIgnoreSelf() {
        return preferences.getBoolean(KEY_IGNORE_SELF, false);
    }

    public void setIgnoreSelf(boolean ignore) {
        preferences.edit().putBoolean(KEY_IGNORE_SELF, ignore).apply();
    }

    public boolean isIgnoreGroupSystem() {
        return preferences.getBoolean(KEY_IGNORE_GROUP_SYSTEM, true);
    }

    public void setIgnoreGroupSystem(boolean ignore) {
        preferences.edit().putBoolean(KEY_IGNORE_GROUP_SYSTEM, ignore).apply();
    }

    public boolean isMediaCaptureEnabled() {
        return preferences.getBoolean(KEY_MEDIA_CAPTURE, true);
    }

    public void setMediaCaptureEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_MEDIA_CAPTURE, enabled).apply();
    }

    public int getRetentionDays() {
        return preferences.getInt(KEY_RETENTION_DAYS, DEFAULT_RETENTION_DAYS);
    }

    public void setRetentionDays(int days) {
        preferences.edit().putInt(KEY_RETENTION_DAYS, days).apply();
    }

    public boolean isAlertsEnabled() {
        return preferences.getBoolean(KEY_ALERTS, true);
    }

    public void setAlertsEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_ALERTS, enabled).apply();
    }

    public boolean isRemovalSuspectsEnabled() {
        return preferences.getBoolean(KEY_REMOVAL_SUSPECTS, false);
    }

    public void setRemovalSuspectsEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_REMOVAL_SUSPECTS, enabled).apply();
    }

    public boolean isMediaScanEnabled() {
        return preferences.getBoolean(KEY_MEDIA_SCAN_ENABLED, false);
    }

    public void setMediaScanEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_MEDIA_SCAN_ENABLED, enabled).apply();
    }

    public boolean isOnlyRecalled() {
        return preferences.getBoolean(KEY_ONLY_RECALLED, false);
    }

    public void setOnlyRecalled(boolean enabled) {
        preferences.edit().putBoolean(KEY_ONLY_RECALLED, enabled).apply();
    }

    public long getMaxMediaBytes() {
        return preferences.getLong(KEY_MAX_MEDIA_BYTES, DEFAULT_MAX_MEDIA_BYTES);
    }

    public void setMaxMediaBytes(long bytes) {
        preferences.edit().putLong(KEY_MAX_MEDIA_BYTES, bytes).apply();
    }

    public int getThemeMode() {
        return preferences.getInt(KEY_THEME_MODE, THEME_FOLLOW_SYSTEM);
    }

    public void setThemeMode(int mode) {
        preferences.edit().putInt(KEY_THEME_MODE, mode).apply();
    }

    public boolean wasNotificationPermissionAsked() {
        return preferences.getBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, false);
    }

    public void markNotificationPermissionAsked() {
        preferences.edit().putBoolean(KEY_NOTIFICATION_PERMISSION_ASKED, true).apply();
    }

    public Set<String> getIgnoredConversations() {
        return new HashSet<>(preferences.getStringSet(KEY_IGNORED_CONVERSATIONS, Collections.emptySet()));
    }

    public Set<String> getIgnoredSenders() {
        return new HashSet<>(preferences.getStringSet(KEY_IGNORED_SENDERS, Collections.emptySet()));
    }

    public boolean isConversationIgnored(String conversationKey) {
        return conversationKey != null && getIgnoredConversations().contains(conversationKey);
    }

    public void setConversationIgnored(String conversationKey, boolean ignored) {
        if (conversationKey == null || conversationKey.isEmpty()) {
            return;
        }
        Set<String> keys = getIgnoredConversations();
        if (ignored) {
            keys.add(conversationKey);
        } else {
            keys.remove(conversationKey);
        }
        preferences.edit().putStringSet(KEY_IGNORED_CONVERSATIONS, keys).apply();
    }

    public boolean isSenderIgnored(String senderKey) {
        return senderKey != null && getIgnoredSenders().contains(senderKey);
    }

    public void setSenderIgnored(String senderKey, boolean ignored) {
        if (senderKey == null || senderKey.isEmpty()) {
            return;
        }
        Set<String> keys = getIgnoredSenders();
        if (ignored) {
            keys.add(senderKey);
        } else {
            keys.remove(senderKey);
        }
        preferences.edit().putStringSet(KEY_IGNORED_SENDERS, keys).apply();
    }

    public void clearBlacklist() {
        preferences.edit()
                .remove(KEY_IGNORED_CONVERSATIONS)
                .remove(KEY_IGNORED_SENDERS)
                .apply();
    }

    public FilterSettings buildFilter() {
        FilterSettings.Builder builder = FilterSettings.builder()
                .captureEnabled(isCaptureEnabled())
                .ignoreSelf(isIgnoreSelf())
                .ignoreGroupSystem(isIgnoreGroupSystem());
        for (String key : getIgnoredConversations()) {
            builder.addIgnoredConversation(key);
        }
        for (String key : getIgnoredSenders()) {
            builder.addIgnoredSender(key);
        }
        return builder.build();
    }
}
