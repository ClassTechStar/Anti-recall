/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * 撤回候选。messageDedupKey 指向被撤回的原始消息；signals 记录命中过的全部信号，
 * 用于持久化与 UI 解释（方案 §5.2 recalls.signals）。
 */
public final class RecallCandidate {

    private final String messageDedupKey;
    private final String packageName;
    private final String conversationKey;
    private final String conversationTitle;
    private final String senderName;
    private final String previewText;
    private final long messageTimestamp;
    private final long recalledAt;
    private final float confidence;
    private final RecallReason reason;
    private final RecallStatus status;
    private final List<RecallSignalType> signals;

    public RecallCandidate(String messageDedupKey, String packageName, String conversationKey,
                           String conversationTitle, String senderName, String previewText,
                           long messageTimestamp, long recalledAt, float confidence,
                           RecallReason reason, RecallStatus status) {
        this(messageDedupKey, packageName, conversationKey, conversationTitle, senderName,
                previewText, messageTimestamp, recalledAt, confidence, reason, status,
                signalsForReason(reason));
    }

    public RecallCandidate(String messageDedupKey, String packageName, String conversationKey,
                           String conversationTitle, String senderName, String previewText,
                           long messageTimestamp, long recalledAt, float confidence,
                           RecallReason reason, RecallStatus status,
                           List<RecallSignalType> signals) {
        this.messageDedupKey = messageDedupKey;
        this.packageName = packageName;
        this.conversationKey = conversationKey;
        this.conversationTitle = conversationTitle;
        this.senderName = senderName;
        this.previewText = previewText;
        this.messageTimestamp = messageTimestamp;
        this.recalledAt = recalledAt;
        this.confidence = confidence;
        this.reason = reason;
        this.status = status;
        this.signals = Collections.unmodifiableList(normalizeSignals(signals, reason));
    }

    public String getMessageDedupKey() {
        return messageDedupKey;
    }

    public String getPackageName() {
        return packageName;
    }

    public String getConversationKey() {
        return conversationKey;
    }

    public String getConversationTitle() {
        return conversationTitle;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getPreviewText() {
        return previewText;
    }

    public long getMessageTimestamp() {
        return messageTimestamp;
    }

    public long getRecalledAt() {
        return recalledAt;
    }

    public float getConfidence() {
        return confidence;
    }

    public RecallReason getReason() {
        return reason;
    }

    public RecallStatus getStatus() {
        return status;
    }

    public List<RecallSignalType> getSignals() {
        return signals;
    }

    /**
     * 持久化格式：逗号分隔的信号枚举名，如 NOTIFICATION_UPDATED,NOTIFICATION_REMOVED。
     */
    public String getSignalsCsv() {
        StringBuilder builder = new StringBuilder();
        for (RecallSignalType signal : signals) {
            if (builder.length() > 0) {
                builder.append(',');
            }
            builder.append(signal.name());
        }
        return builder.toString();
    }

    public static List<RecallSignalType> parseSignals(String csv) {
        if (csv == null || csv.trim().isEmpty()) {
            return Collections.emptyList();
        }
        Set<RecallSignalType> set = EnumSet.noneOf(RecallSignalType.class);
        for (String part : csv.split(",")) {
            String name = part.trim();
            if (name.isEmpty()) {
                continue;
            }
            try {
                set.add(RecallSignalType.valueOf(name));
            } catch (IllegalArgumentException ignored) {
                // 未知信号（版本差异）忽略，避免旧数据阻断读取。
            }
        }
        return new ArrayList<>(set);
    }

    private static List<RecallSignalType> signalsForReason(RecallReason reason) {
        if (reason == RecallReason.NOTIFICATION_REMOVED) {
            return Collections.singletonList(RecallSignalType.NOTIFICATION_REMOVED);
        }
        if (reason == RecallReason.ACCESSIBILITY_TEXT) {
            return Collections.singletonList(RecallSignalType.ACCESSIBILITY_TEXT);
        }
        if (reason == RecallReason.SYNC_TEXT) {
            return Collections.singletonList(RecallSignalType.SYNC_TEXT);
        }
        return Collections.singletonList(RecallSignalType.NOTIFICATION_UPDATED);
    }

    private static List<RecallSignalType> normalizeSignals(List<RecallSignalType> signals,
                                                            RecallReason reason) {
        if (signals == null || signals.isEmpty()) {
            return signalsForReason(reason);
        }
        Set<RecallSignalType> set = EnumSet.noneOf(RecallSignalType.class);
        for (RecallSignalType signal : signals) {
            if (signal != null) {
                set.add(signal);
            }
        }
        return new ArrayList<>(set);
    }
}
