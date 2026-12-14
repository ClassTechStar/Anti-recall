/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.filter;

import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;

/**
 * 捕获过滤策略。丢弃原因会进 events（需求 93/94/95），不记录正文。
 */
public final class CaptureFilterPolicy {

    private final FilterSettings settings;

    public CaptureFilterPolicy(FilterSettings settings) {
        this.settings = settings == null ? FilterSettings.defaults() : settings;
    }

    public FilterDecision evaluate(MsgEnvelope message) {
        if (message == null) {
            return FilterDecision.drop("null_message");
        }
        if (!settings.isCaptureEnabled()) {
            return FilterDecision.drop("capture_disabled");
        }
        if (message.getKind() == MessageKind.RECALL_NOTICE) {
            return FilterDecision.drop("recall_notice");
        }
        if (settings.isIgnoreSelf() && message.getSender().isSelf()) {
            return FilterDecision.drop("self_message");
        }
        if (settings.getIgnoredConversationKeys().contains(message.getConversationKey())) {
            return FilterDecision.drop("conversation_blacklisted");
        }
        if (settings.getIgnoredSenderKeys().contains(message.getSender().getKey())) {
            return FilterDecision.drop("sender_blacklisted");
        }
        if (settings.getBlockedKinds().contains(message.getKind())) {
            return FilterDecision.drop("kind_blocked");
        }
        if (settings.isIgnoreGroupSystem() && message.getKind() == MessageKind.SYSTEM) {
            return FilterDecision.drop("group_system");
        }
        return FilterDecision.store();
    }

    public FilterSettings getSettings() {
        return settings;
    }
}
