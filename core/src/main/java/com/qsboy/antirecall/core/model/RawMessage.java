/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * MessagingStyle 中的单条原始消息。
 */
public final class RawMessage {

    private final String text;
    private final String senderName;
    private final long timestamp;
    private final String dataUri;
    private final String mimeType;

    public RawMessage(String text, String senderName, long timestamp, String dataUri, String mimeType) {
        this.text = text == null ? "" : text;
        this.senderName = senderName == null ? "" : senderName;
        this.timestamp = timestamp;
        this.dataUri = dataUri;
        this.mimeType = mimeType;
    }

    public String getText() {
        return text;
    }

    public String getSenderName() {
        return senderName;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public String getDataUri() {
        return dataUri;
    }

    public String getMimeType() {
        return mimeType;
    }
}
