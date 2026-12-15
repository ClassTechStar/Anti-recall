/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * 事件不保存正文，只保存可解释的类型与原因，避免隐私日志二次泄露。
 */
public final class NormalizationEvent {

    private final EventType type;
    private final String packageName;
    private final String conversationKey;
    private final String conversationTitle;
    private final String detail;
    private final long timestamp;
    private final String appVersion;

    public NormalizationEvent(EventType type, String packageName, String conversationKey,
                              String conversationTitle, String detail, long timestamp) {
        this(type, packageName, conversationKey, conversationTitle, detail, timestamp, null);
    }

    public NormalizationEvent(EventType type, String packageName, String conversationKey,
                              String conversationTitle, String detail, long timestamp,
                              String appVersion) {
        this.type = type;
        this.packageName = packageName;
        this.conversationKey = conversationKey;
        this.conversationTitle = conversationTitle;
        this.detail = detail;
        this.timestamp = timestamp;
        this.appVersion = appVersion;
    }

    public EventType getType() {
        return type;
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

    public String getDetail() {
        return detail;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getAppVersion() {
        return appVersion;
    }
}
