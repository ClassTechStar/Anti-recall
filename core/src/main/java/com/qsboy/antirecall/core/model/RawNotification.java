/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 与 Android 解耦的通知快照。App 层负责把 StatusBarNotification 映射到该类。
 */
public final class RawNotification {

    private final String packageName;
    private final String key;
    private final int id;
    private final String tag;
    private final long postTime;
    private final String title;
    private final String text;
    private final String bigText;
    private final String subText;
    private final String conversationTitle;
    private final String category;
    private final String targetAppVersion;
    private final boolean groupSummary;
    private final boolean groupConversation;
    private final boolean ongoing;
    private final String largeIconRef;
    private final List<RawMessage> messages;
    private final Map<String, String> extras;

    private RawNotification(Builder builder) {
        this.packageName = builder.packageName;
        this.key = builder.key;
        this.id = builder.id;
        this.tag = builder.tag;
        this.postTime = builder.postTime;
        this.title = builder.title;
        this.text = builder.text;
        this.bigText = builder.bigText;
        this.subText = builder.subText;
        this.conversationTitle = builder.conversationTitle;
        this.category = builder.category;
        this.targetAppVersion = builder.targetAppVersion;
        this.groupSummary = builder.groupSummary;
        this.groupConversation = builder.groupConversation;
        this.ongoing = builder.ongoing;
        this.largeIconRef = builder.largeIconRef;
        this.messages = Collections.unmodifiableList(new ArrayList<>(builder.messages));
        this.extras = Collections.unmodifiableMap(new LinkedHashMap<>(builder.extras));
    }

    public String getPackageName() {
        return packageName;
    }

    public String getKey() {
        return key;
    }

    public int getId() {
        return id;
    }

    public String getTag() {
        return tag;
    }

    public long getPostTime() {
        return postTime;
    }

    public String getTitle() {
        return title;
    }

    public String getText() {
        return text;
    }

    public String getBigText() {
        return bigText;
    }

    public String getSubText() {
        return subText;
    }

    public String getConversationTitle() {
        return conversationTitle;
    }

    public String getCategory() {
        return category;
    }

    public String getTargetAppVersion() {
        return targetAppVersion;
    }

    public boolean isGroupSummary() {
        return groupSummary;
    }

    /**
     * MessagingStyle 的 android.isGroupConversation（Android 11+ 由目标 App 设置）。
     */
    public boolean isGroupConversation() {
        return groupConversation;
    }

    public boolean isOngoing() {
        return ongoing;
    }

    public String getLargeIconRef() {
        return largeIconRef;
    }

    public List<RawMessage> getMessages() {
        return messages;
    }

    public Map<String, String> getExtras() {
        return extras;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private String packageName = "";
        private String key = "";
        private int id;
        private String tag;
        private long postTime;
        private String title;
        private String text;
        private String bigText;
        private String subText;
        private String conversationTitle;
        private String category;
        private String targetAppVersion;
        private boolean groupSummary;
        private boolean groupConversation;
        private boolean ongoing;
        private String largeIconRef;
        private final List<RawMessage> messages = new ArrayList<>();
        private final Map<String, String> extras = new LinkedHashMap<>();

        public Builder packageName(String value) {
            this.packageName = value;
            return this;
        }

        public Builder key(String value) {
            this.key = value;
            return this;
        }

        public Builder id(int value) {
            this.id = value;
            return this;
        }

        public Builder tag(String value) {
            this.tag = value;
            return this;
        }

        public Builder postTime(long value) {
            this.postTime = value;
            return this;
        }

        public Builder title(String value) {
            this.title = value;
            return this;
        }

        public Builder text(String value) {
            this.text = value;
            return this;
        }

        public Builder bigText(String value) {
            this.bigText = value;
            return this;
        }

        public Builder subText(String value) {
            this.subText = value;
            return this;
        }

        public Builder conversationTitle(String value) {
            this.conversationTitle = value;
            return this;
        }

        public Builder category(String value) {
            this.category = value;
            return this;
        }

        public Builder targetAppVersion(String value) {
            this.targetAppVersion = value;
            return this;
        }

        public Builder groupSummary(boolean value) {
            this.groupSummary = value;
            return this;
        }

        public Builder groupConversation(boolean value) {
            this.groupConversation = value;
            return this;
        }

        public Builder ongoing(boolean value) {
            this.ongoing = value;
            return this;
        }

        public Builder largeIconRef(String value) {
            this.largeIconRef = value;
            return this;
        }

        public Builder addMessage(RawMessage message) {
            if (message != null) {
                this.messages.add(message);
            }
            return this;
        }

        public Builder messages(List<RawMessage> value) {
            this.messages.clear();
            if (value != null) {
                this.messages.addAll(value);
            }
            return this;
        }

        public Builder putExtra(String key, String value) {
            if (key != null && value != null) {
                this.extras.put(key, value);
            }
            return this;
        }

        public RawNotification build() {
            if (packageName == null || packageName.isEmpty()) {
                throw new IllegalStateException("packageName is required");
            }
            if (key == null || key.isEmpty()) {
                key = packageName + "|" + id + "|" + (tag == null ? "" : tag);
            }
            return new RawNotification(this);
        }
    }
}
