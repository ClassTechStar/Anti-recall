/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;
import android.content.SharedPreferences;

import com.qsboy.antirecall.core.filter.FilterSettings;
import com.qsboy.antirecall.core.recall.AdaptiveRecallThreshold;
import com.qsboy.antirecall.core.util.Hashes;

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
    private static final String KEY_RECALL_NOTIFY = "recall_notify";
    private static final String KEY_RECALL_THRESHOLD = "recall_threshold";
    private static final String KEY_RECALL_DECIDED = "recall_decided";
    private static final String KEY_RECALL_FALSE_POSITIVES = "recall_false_positives";
    private static final String KEY_SCENE_PRESET = "scene_preset";
    private static final String KEY_SCREEN_CAPTURE = "screen_capture";
    private static final String KEY_SECURE_SCREEN = "secure_screen";
    private static final String KEY_PRIVACY_LOCK = "privacy_lock";
    private static final String KEY_TELEMETRY = "telemetry_enabled";
    private static final String KEY_RULE_CHECK_DUE = "rule_check_due";
    private static final String KEY_PRIVACY_PIN_HASH = "privacy_pin_hash";
    private static final String KEY_ONBOARDING_DONE = "onboarding_done";

    public static final int DEFAULT_RETENTION_DAYS = 90;
    public static final long DEFAULT_MAX_MEDIA_BYTES = 1024L * 1024 * 1024;
    public static final int THEME_FOLLOW_SYSTEM = -1;
    /** 单文件超过 32MB 不落盘，媒体状态记为 TOO_LARGE（方案 §5.5）。 */
    public static final long MAX_MEDIA_FILE_BYTES = 32L * 1024 * 1024;

    /** 场景预设（方案 §13）。 */
    public static final String SCENE_CUSTOM = "CUSTOM";
    public static final String SCENE_PERFORMANCE = "PERFORMANCE";
    public static final String SCENE_PRIVACY = "PRIVACY";
    public static final String SCENE_RECALL_ONLY = "RECALL_ONLY";
    public static final String SCENE_ELDER = "ELDER";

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

    public boolean isRecallNotifyEnabled() {
        return preferences.getBoolean(KEY_RECALL_NOTIFY, true);
    }

    public void setRecallNotifyEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_RECALL_NOTIFY, enabled).apply();
    }

    public float getRecallThreshold() {
        return AdaptiveRecallThreshold.clamp(
                preferences.getFloat(KEY_RECALL_THRESHOLD, AdaptiveRecallThreshold.BASE_THRESHOLD));
    }

    public void setRecallThreshold(float threshold) {
        preferences.edit().putFloat(KEY_RECALL_THRESHOLD,
                AdaptiveRecallThreshold.clamp(threshold)).apply();
    }

    public int getRecallDecided() {
        return preferences.getInt(KEY_RECALL_DECIDED, 0);
    }

    public int getRecallFalsePositives() {
        return preferences.getInt(KEY_RECALL_FALSE_POSITIVES, 0);
    }

    /**
     * 每产生一条「已撤回」结论计数一次，用于自适应阈值分母（方案 §6/§12）。
     */
    public void recordRecallDecision() {
        int decided = getRecallDecided() + 1;
        preferences.edit().putInt(KEY_RECALL_DECIDED, decided).apply();
        recomputeThreshold(decided, getRecallFalsePositives());
    }

    /**
     * 用户标记误报：累计误报数并按 >2% 规则上调 0.05（只升不降）。
     */
    public void resetRecallFeedback() {
        preferences.edit()
                .putFloat(KEY_RECALL_THRESHOLD, AdaptiveRecallThreshold.BASE_THRESHOLD)
                .putInt(KEY_RECALL_DECIDED, 0)
                .putInt(KEY_RECALL_FALSE_POSITIVES, 0)
                .apply();
    }

    public float recordRecallFalsePositive() {
        int falsePositives = getRecallFalsePositives() + 1;
        int decided = Math.max(getRecallDecided(), falsePositives);
        preferences.edit()
                .putInt(KEY_RECALL_FALSE_POSITIVES, falsePositives)
                .putInt(KEY_RECALL_DECIDED, decided)
                .apply();
        return recomputeThreshold(decided, falsePositives);
    }

    private float recomputeThreshold(int decided, int falsePositives) {
        float current = getRecallThreshold();
        float next = AdaptiveRecallThreshold.nextThreshold(current, decided, falsePositives);
        if (next != current) {
            preferences.edit().putFloat(KEY_RECALL_THRESHOLD, next).apply();
        }
        return next;
    }

    public boolean isRuleCheckDue() {
        return preferences.getBoolean(KEY_RULE_CHECK_DUE, false);
    }

    public void setRuleCheckDue(boolean due) {
        preferences.edit().putBoolean(KEY_RULE_CHECK_DUE, due).apply();
    }

    public boolean isScreenCaptureEnabled() {
        return preferences.getBoolean(KEY_SCREEN_CAPTURE, true);
    }

    public void setScreenCaptureEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_SCREEN_CAPTURE, enabled).apply();
    }

    public boolean isSecureScreenEnabled() {
        return preferences.getBoolean(KEY_SECURE_SCREEN, true);
    }

    public void setSecureScreenEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_SECURE_SCREEN, enabled).apply();
    }

    public boolean isPrivacyLockEnabled() {
        return preferences.getBoolean(KEY_PRIVACY_LOCK, false);
    }

    public void setPrivacyLockEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_PRIVACY_LOCK, enabled).apply();
    }

    public boolean hasPrivacyPin() {
        String hash = preferences.getString(KEY_PRIVACY_PIN_HASH, null);
        return hash != null && !hash.isEmpty();
    }

    public void setPrivacyPin(String pin) {
        preferences.edit().putString(KEY_PRIVACY_PIN_HASH,
                pin == null || pin.isEmpty() ? null : Hashes.sha256Hex(pin)).apply();
    }

    public boolean verifyPrivacyPin(String pin) {
        String hash = preferences.getString(KEY_PRIVACY_PIN_HASH, null);
        return hash != null && pin != null && hash.equals(Hashes.sha256Hex(pin));
    }

    public boolean isOnboardingDone() {
        return preferences.getBoolean(KEY_ONBOARDING_DONE, false);
    }

    public void setOnboardingDone(boolean done) {
        preferences.edit().putBoolean(KEY_ONBOARDING_DONE, done).apply();
    }

    public boolean isTelemetryEnabled() {
        // 方案 §12：可选匿名遥测默认关闭；当前版本零外联，不进行任何上报。
        return preferences.getBoolean(KEY_TELEMETRY, false);
    }

    public void setTelemetryEnabled(boolean enabled) {
        preferences.edit().putBoolean(KEY_TELEMETRY, enabled).apply();
    }

    public String getScenePreset() {
        return preferences.getString(KEY_SCENE_PRESET, SCENE_CUSTOM);
    }

    /**
     * 应用场景预设（方案 §13）。仅调整既有设置项，不触碰数据与权限。
     */
    public void applyScenePreset(String preset) {
        String scene = preset == null ? SCENE_CUSTOM : preset;
        switch (scene) {
            case SCENE_PERFORMANCE:
                setScreenCaptureEnabled(false);
                setMediaScanEnabled(false);
                setRemovalSuspectsEnabled(false);
                break;
            case SCENE_PRIVACY:
                setScreenCaptureEnabled(false);
                setSecureScreenEnabled(true);
                setPrivacyLockEnabled(true);
                setTelemetryEnabled(false);
                break;
            case SCENE_RECALL_ONLY:
                setOnlyRecalled(true);
                break;
            case SCENE_ELDER:
                setRetentionDays(30);
                break;
            default:
                break;
        }
        preferences.edit().putString(KEY_SCENE_PRESET, scene).apply();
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
