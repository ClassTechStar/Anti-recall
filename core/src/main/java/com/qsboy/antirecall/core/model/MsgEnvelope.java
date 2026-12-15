/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * 解析器归一化后的通用消息信封（方案 §6.1 的 MsgEnvelope）。
 */
public final class MsgEnvelope {

    private final String packageName;
    private final String notificationKey;
    private final String conversationKey;
    private final String conversationTitle;
    private final ConversationType conversationType;
    private final SenderRef sender;
    private final MessageKind kind;
    private final String text;
    private final long timestamp;
    private final long capturedAt;
    private final String dedupKey;
    private final java.util.Map<String, String> extras;
    private final CaptureSource source;
    private final float confidence;
    private final String parserVersion;
    private final String appVersion;
    private final boolean contentHidden;
    private final String mediaRef;
    private final String mediaMime;
    private final long postTime;
    private final long receivedAt;
    private final long messageTimestamp;
    private final MediaState mediaState;

    private MsgEnvelope(Builder builder) {
        this.packageName = builder.packageName;
        this.notificationKey = builder.notificationKey;
        this.conversationKey = builder.conversationKey;
        this.conversationTitle = builder.conversationTitle;
        this.conversationType = builder.conversationType;
        this.sender = builder.sender;
        this.kind = builder.kind;
        this.text = builder.text;
        this.timestamp = builder.timestamp;
        this.capturedAt = builder.capturedAt;
        this.dedupKey = builder.dedupKey;
        this.extras = builder.extras == null
                ? java.util.Collections.emptyMap()
                : java.util.Collections.unmodifiableMap(new java.util.LinkedHashMap<>(builder.extras));
        this.source = builder.source;
        this.confidence = builder.confidence;
        this.parserVersion = builder.parserVersion;
        this.appVersion = builder.appVersion;
        this.contentHidden = builder.contentHidden;
        this.mediaRef = builder.mediaRef;
        this.mediaMime = builder.mediaMime;
        this.postTime = builder.postTime > 0 ? builder.postTime : builder.timestamp;
        this.receivedAt = builder.receivedAt > 0 ? builder.receivedAt : builder.capturedAt;
        this.messageTimestamp = builder.messageTimestamp > 0
                ? builder.messageTimestamp : builder.timestamp;
        this.mediaState = builder.mediaState;
    }

    public String getPackageName() {
        return packageName;
    }

    public String getNotificationKey() {
        return notificationKey;
    }

    public String getConversationKey() {
        return conversationKey;
    }

    public String getConversationTitle() {
        return conversationTitle;
    }

    public ConversationType getConversationType() {
        return conversationType;
    }

    public SenderRef getSender() {
        return sender;
    }

    public MessageKind getKind() {
        return kind;
    }

    public String getText() {
        return text;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public long getCapturedAt() {
        return capturedAt;
    }

    public String getDedupKey() {
        return dedupKey;
    }

    public java.util.Map<String, String> getExtras() {
        return extras;
    }

    public CaptureSource getSource() {
        return source;
    }

    public float getConfidence() {
        return confidence;
    }

    public String getParserVersion() {
        return parserVersion;
    }

    public String getAppVersion() {
        return appVersion;
    }

    public boolean isContentHidden() {
        return contentHidden;
    }

    public String getMediaRef() {
        return mediaRef;
    }

    public String getMediaMime() {
        return mediaMime;
    }

    /** 通知 postTime（方案 §5.3 原始时间第一优先级）。 */
    public long getPostTime() {
        return postTime;
    }

    /** 接收时刻（方案 §5.2 timestamp_recv）。 */
    public long getReceivedAt() {
        return receivedAt;
    }

    /** MessagingStyle 单条消息时间（无则回退到有效时间戳）。 */
    public long getMessageTimestamp() {
        return messageTimestamp;
    }

    /** 媒体三态；null 表示尚未判定。 */
    public MediaState getMediaState() {
        return mediaState;
    }

    public Builder toBuilder() {
        return new Builder()
                .packageName(packageName)
                .notificationKey(notificationKey)
                .conversationKey(conversationKey)
                .conversationTitle(conversationTitle)
                .conversationType(conversationType)
                .sender(sender)
                .kind(kind)
                .text(text)
                .timestamp(timestamp)
                .capturedAt(capturedAt)
                .dedupKey(dedupKey)
                .extras(extras)
                .source(source)
                .confidence(confidence)
                .parserVersion(parserVersion)
                .appVersion(appVersion)
                .contentHidden(contentHidden)
                .mediaRef(mediaRef)
                .mediaMime(mediaMime)
                .postTime(postTime)
                .receivedAt(receivedAt)
                .messageTimestamp(messageTimestamp)
                .mediaState(mediaState);
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String packageName;
        private String notificationKey;
        private String conversationKey;
        private String conversationTitle;
        private ConversationType conversationType = ConversationType.UNKNOWN;
        private SenderRef sender;
        private MessageKind kind = MessageKind.TEXT;
        private String text = "";
        private long timestamp;
        private long capturedAt;
        private String dedupKey;
        private java.util.Map<String, String> extras;
        private CaptureSource source = CaptureSource.NOTIFICATION;
        private float confidence = 1.0f;
        private String parserVersion;
        private String appVersion;
        private boolean contentHidden;
        private String mediaRef;
        private String mediaMime;
        private long postTime;
        private long receivedAt;
        private long messageTimestamp;
        private MediaState mediaState;

        public Builder packageName(String value) {
            this.packageName = value;
            return this;
        }

        public Builder notificationKey(String value) {
            this.notificationKey = value;
            return this;
        }

        public Builder conversationKey(String value) {
            this.conversationKey = value;
            return this;
        }

        public Builder conversationTitle(String value) {
            this.conversationTitle = value;
            return this;
        }

        public Builder conversationType(ConversationType value) {
            this.conversationType = value;
            return this;
        }

        public Builder sender(SenderRef value) {
            this.sender = value;
            return this;
        }

        public Builder kind(MessageKind value) {
            this.kind = value;
            return this;
        }

        public Builder text(String value) {
            this.text = value == null ? "" : value;
            return this;
        }

        public Builder timestamp(long value) {
            this.timestamp = value;
            return this;
        }

        public Builder capturedAt(long value) {
            this.capturedAt = value;
            return this;
        }

        public Builder dedupKey(String value) {
            this.dedupKey = value;
            return this;
        }

        public Builder extras(java.util.Map<String, String> value) {
            this.extras = value;
            return this;
        }

        public Builder source(CaptureSource value) {
            this.source = value;
            return this;
        }

        public Builder confidence(float value) {
            this.confidence = value;
            return this;
        }

        public Builder parserVersion(String value) {
            this.parserVersion = value;
            return this;
        }

        public Builder appVersion(String value) {
            this.appVersion = value;
            return this;
        }

        public Builder contentHidden(boolean value) {
            this.contentHidden = value;
            return this;
        }

        public Builder mediaRef(String value) {
            this.mediaRef = value;
            return this;
        }

        public Builder mediaMime(String value) {
            this.mediaMime = value;
            return this;
        }

        public Builder postTime(long value) {
            this.postTime = value;
            return this;
        }

        public Builder receivedAt(long value) {
            this.receivedAt = value;
            return this;
        }

        public Builder messageTimestamp(long value) {
            this.messageTimestamp = value;
            return this;
        }

        public Builder mediaState(MediaState value) {
            this.mediaState = value;
            return this;
        }

        public MsgEnvelope build() {
            if (packageName == null || packageName.isEmpty()) {
                throw new IllegalStateException("packageName is required");
            }
            if (conversationKey == null || conversationKey.isEmpty()) {
                throw new IllegalStateException("conversationKey is required");
            }
            if (conversationTitle == null) {
                conversationTitle = "";
            }
            if (sender == null) {
                throw new IllegalStateException("sender is required");
            }
            if (kind == null) {
                kind = MessageKind.UNKNOWN;
            }
            if (source == null) {
                source = CaptureSource.NOTIFICATION;
            }
            if (dedupKey == null) {
                dedupKey = com.qsboy.antirecall.core.parse.DedupKey.of(
                        packageName, conversationKey, sender.getKey(), text, timestamp);
            }
            return new MsgEnvelope(this);
        }
    }
}
