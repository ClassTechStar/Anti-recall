/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

/**
 * 撤回候选。messageDedupKey 指向被撤回的原始消息。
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

    public RecallCandidate(String messageDedupKey, String packageName, String conversationKey,
                           String conversationTitle, String senderName, String previewText,
                           long messageTimestamp, long recalledAt, float confidence,
                           RecallReason reason, RecallStatus status) {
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
}
