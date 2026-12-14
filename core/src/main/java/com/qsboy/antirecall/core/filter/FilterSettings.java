/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.filter;

import com.qsboy.antirecall.core.model.MessageKind;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 过滤设置（需求 51–63 的可落地部分）。黑名单以稳定 key 存储，不存昵称原文。
 */
public final class FilterSettings {

    private final boolean captureEnabled;
    private final boolean ignoreSelf;
    private final boolean ignoreGroupSystem;
    private final Set<String> ignoredConversationKeys;
    private final Set<String> ignoredSenderKeys;
    private final Set<MessageKind> blockedKinds;

    private FilterSettings(Builder builder) {
        this.captureEnabled = builder.captureEnabled;
        this.ignoreSelf = builder.ignoreSelf;
        this.ignoreGroupSystem = builder.ignoreGroupSystem;
        this.ignoredConversationKeys = Collections.unmodifiableSet(
                new LinkedHashSet<>(builder.ignoredConversationKeys));
        this.ignoredSenderKeys = Collections.unmodifiableSet(
                new LinkedHashSet<>(builder.ignoredSenderKeys));
        this.blockedKinds = Collections.unmodifiableSet(
                new LinkedHashSet<>(builder.blockedKinds));
    }

    public static FilterSettings defaults() {
        return builder().build();
    }

    public boolean isCaptureEnabled() {
        return captureEnabled;
    }

    public boolean isIgnoreSelf() {
        return ignoreSelf;
    }

    public boolean isIgnoreGroupSystem() {
        return ignoreGroupSystem;
    }

    public Set<String> getIgnoredConversationKeys() {
        return ignoredConversationKeys;
    }

    public Set<String> getIgnoredSenderKeys() {
        return ignoredSenderKeys;
    }

    public Set<MessageKind> getBlockedKinds() {
        return blockedKinds;
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private boolean captureEnabled = true;
        private boolean ignoreSelf;
        private boolean ignoreGroupSystem = true;
        private final Set<String> ignoredConversationKeys = new LinkedHashSet<>();
        private final Set<String> ignoredSenderKeys = new LinkedHashSet<>();
        private final Set<MessageKind> blockedKinds = new LinkedHashSet<>();

        public Builder captureEnabled(boolean value) {
            this.captureEnabled = value;
            return this;
        }

        public Builder ignoreSelf(boolean value) {
            this.ignoreSelf = value;
            return this;
        }

        public Builder ignoreGroupSystem(boolean value) {
            this.ignoreGroupSystem = value;
            return this;
        }

        public Builder addIgnoredConversation(String conversationKey) {
            if (conversationKey != null) {
                this.ignoredConversationKeys.add(conversationKey);
            }
            return this;
        }

        public Builder addIgnoredSender(String senderKey) {
            if (senderKey != null) {
                this.ignoredSenderKeys.add(senderKey);
            }
            return this;
        }

        public Builder blockKind(MessageKind kind) {
            if (kind != null) {
                this.blockedKinds.add(kind);
            }
            return this;
        }

        public FilterSettings build() {
            return new FilterSettings(this);
        }
    }
}
