/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

/**
 * 无障碍增强路径的撤回信号（只保留撤回文案与时间，不携带聊天内容）。
 */
public final class RecallSignal {

    private final String packageName;
    private final String conversationTitle;
    private final String text;
    private final long eventTime;
    private final RecallSignalType type;

    public RecallSignal(String packageName, String conversationTitle, String text, long eventTime) {
        this(packageName, conversationTitle, text, eventTime, RecallSignalType.ACCESSIBILITY_TEXT);
    }

    public RecallSignal(String packageName, String conversationTitle, String text, long eventTime,
                        RecallSignalType type) {
        this.packageName = packageName;
        this.conversationTitle = conversationTitle;
        this.text = text;
        this.eventTime = eventTime;
        this.type = type == null ? RecallSignalType.ACCESSIBILITY_TEXT : type;
    }

    public String getPackageName() {
        return packageName;
    }

    public String getConversationTitle() {
        return conversationTitle;
    }

    public String getText() {
        return text;
    }

    public long getEventTime() {
        return eventTime;
    }

    public RecallSignalType getType() {
        return type;
    }
}
