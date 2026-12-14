/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.EventType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;
import com.qsboy.antirecall.core.model.RawMessage;
import com.qsboy.antirecall.core.model.RawNotification;
import com.qsboy.antirecall.core.model.SenderRef;
import com.qsboy.antirecall.core.time.Clock;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 通知归一化：MessagingStyle 优先，标题/正文启发式兜底。
 * 输出统一 MsgEnvelope，后续存储与撤回推断只依赖这一层（方案 §6.1）。
 */
public final class NotificationNormalizer {

    private final ParserRegistry registry;
    private final Clock clock;

    public NotificationNormalizer(ParserRegistry registry, Clock clock) {
        this.registry = registry;
        this.clock = clock;
    }

    public NormalizationResult normalize(RawNotification raw) {
        if (raw == null) {
            return NormalizationResult.empty();
        }

        ParserConfig config = registry.resolve(raw.getPackageName());
        boolean parserFallback = !registry.hasSpecificConfig(raw.getPackageName());
        List<NormalizationEvent> events = new ArrayList<>();

        if (raw.isGroupSummary()) {
            // 折叠通知只做会话计数，绝不入库，避免与子通知双发重复（需求 30 / P1-4）。
            return new NormalizationResult(new ArrayList<>(), events,
                    true, false, false, parserFallback);
        }

        if (!config.isAllowedCategory(raw.getCategory())) {
            events.add(new NormalizationEvent(EventType.CATEGORY_IGNORED, raw.getPackageName(),
                    ConversationKeys.of(raw.getPackageName(), safeTitle(raw.getTitle())),
                    safeTitle(raw.getTitle()), "category=" + raw.getCategory(), now(raw)));
            return new NormalizationResult(new ArrayList<>(), events,
                    false, true, false, parserFallback);
        }

        String rawTitle = firstNonBlank(raw.getConversationTitle(), raw.getTitle());
        String title = config.normalizeTitle(rawTitle);
        String body = firstNonBlank(raw.getBigText(), raw.getText());
        long capturedAt = clock.now();

        if (config.isRecallText(body)) {
            // 撤回通知不是消息，交给 RecallInferenceEngine 处理。
            return new NormalizationResult(new ArrayList<>(), events,
                    false, false, true, parserFallback);
        }

        List<MsgEnvelope> messages;
        if (!raw.getMessages().isEmpty()) {
            messages = fromMessagingStyle(raw, config, title, capturedAt, events);
        } else {
            messages = fromPlainText(raw, config, title, body, capturedAt, events);
        }

        if (parserFallback) {
            events.add(new NormalizationEvent(EventType.PARSER_FALLBACK, raw.getPackageName(),
                    messages.isEmpty() ? ConversationKeys.of(raw.getPackageName(), title)
                            : messages.get(0).getConversationKey(),
                    title, "no parser config", now(raw)));
        }

        return new NormalizationResult(messages, events, false, false, false, parserFallback);
    }

    private List<MsgEnvelope> fromMessagingStyle(RawNotification raw, ParserConfig config,
                                                 String title, long capturedAt,
                                                 List<NormalizationEvent> events) {
        List<RawMessage> rawMessages = raw.getMessages();
        List<MsgEnvelope> envelopes = new ArrayList<>();

        String conversationTitle = title;
        if (conversationTitle.isEmpty() && !rawMessages.isEmpty()) {
            conversationTitle = config.normalizeTitle(rawMessages.get(rawMessages.size() - 1).getSenderName());
        }
        if (conversationTitle.isEmpty()) {
            conversationTitle = config.getDisplayName();
        }

        String conversationKey = ConversationKeys.of(raw.getPackageName(), conversationTitle);
        Set<String> distinctSenders = new LinkedHashSet<>();
        for (RawMessage rawMessage : rawMessages) {
            if (!rawMessage.getSenderName().trim().isEmpty()) {
                distinctSenders.add(rawMessage.getSenderName().trim());
            }
        }
        ConversationType conversationType = decideConversationType(config, conversationTitle,
                distinctSenders, raw.isGroupConversation());

        int start = Math.max(0, rawMessages.size() - config.getMaxMessagesPerNotification());
        for (int i = start; i < rawMessages.size(); i++) {
            RawMessage rawMessage = rawMessages.get(i);
            String senderName = rawMessage.getSenderName().trim();
            String text = rawMessage.getText().trim();

            if (senderName.isEmpty()) {
                SenderSplit split = config.splitSender(text);
                if (split.matched()) {
                    senderName = split.getSenderName();
                    text = split.getBody();
                }
            }
            if (senderName.isEmpty()) {
                senderName = conversationTitle;
            }
            if (text.isEmpty() && (rawMessage.getDataUri() == null || rawMessage.getDataUri().isEmpty())) {
                continue;
            }

            if (config.isHiddenPlaceholder(text)) {
                events.add(new NormalizationEvent(EventType.HIDDEN_CONTENT, raw.getPackageName(),
                        conversationKey, conversationTitle, "hidden_placeholder", now(raw)));
                continue;
            }

            MessageKind kind = config.inferKind(text, rawMessage.getMimeType(), rawMessage.getDataUri());
            String mediaRef = emptyToNull(rawMessage.getDataUri());
            if (mediaRef == null && kind == MessageKind.IMAGE) {
                mediaRef = emptyToNull(raw.getLargeIconRef());
            }

            boolean self = config.isSelfName(senderName);
            SenderRef sender = SenderRef.of(
                    ConversationKeys.senderKey(raw.getPackageName(), conversationKey, senderName),
                    senderName, null, self);

            envelopes.add(MsgEnvelope.builder()
                    .packageName(raw.getPackageName())
                    .notificationKey(raw.getKey())
                    .conversationKey(conversationKey)
                    .conversationTitle(conversationTitle)
                    .conversationType(conversationType)
                    .sender(sender)
                    .kind(kind)
                    .text(text)
                    .timestamp(rawMessage.getTimestamp() > 0 ? rawMessage.getTimestamp() : raw.getPostTime())
                    .capturedAt(capturedAt)
                    .extras(raw.getExtras())
                    .source(com.qsboy.antirecall.core.model.CaptureSource.NOTIFICATION)
                    .confidence(1.0f)
                    .parserVersion(config.getVersion())
                    .appVersion(raw.getTargetAppVersion())
                    .mediaRef(mediaRef)
                    .mediaMime(rawMessage.getMimeType())
                    .build());
        }
        return envelopes;
    }

    private List<MsgEnvelope> fromPlainText(RawNotification raw, ParserConfig config,
                                            String title, String body, long capturedAt,
                                            List<NormalizationEvent> events) {
        List<MsgEnvelope> envelopes = new ArrayList<>();
        if (body == null || body.trim().isEmpty()) {
            return envelopes;
        }

        String conversationTitle = title;
        String senderName = "";
        String text = body.trim();

        SenderSplit split = config.splitSender(text);
        if (split.matched()) {
            senderName = split.getSenderName();
            text = split.getBody();
        }

        if (conversationTitle.isEmpty()) {
            conversationTitle = senderName;
        }
        if (conversationTitle.isEmpty()) {
            conversationTitle = config.getDisplayName();
        }

        if (config.isHiddenPlaceholder(text)) {
            events.add(new NormalizationEvent(EventType.HIDDEN_CONTENT, raw.getPackageName(),
                    ConversationKeys.of(raw.getPackageName(), conversationTitle), conversationTitle,
                    "hidden_placeholder", now(raw)));
            return envelopes;
        }

        if (senderName.isEmpty()) {
            senderName = conversationTitle;
        }

        ConversationType conversationType = ConversationType.PRIVATE;
        if (raw.isGroupConversation() || config.isGroupTitle(conversationTitle)
                || (!senderName.equals(conversationTitle) && split.matched())) {
            conversationType = ConversationType.GROUP;
        }

        String conversationKey = ConversationKeys.of(raw.getPackageName(), conversationTitle);
        MessageKind kind = config.inferKind(text, null, null);
        boolean self = config.isSelfName(senderName);
        SenderRef sender = SenderRef.of(
                ConversationKeys.senderKey(raw.getPackageName(), conversationKey, senderName),
                senderName, null, self);

        envelopes.add(MsgEnvelope.builder()
                .packageName(raw.getPackageName())
                .notificationKey(raw.getKey())
                .conversationKey(conversationKey)
                .conversationTitle(conversationTitle)
                .conversationType(conversationType)
                .sender(sender)
                .kind(kind)
                .text(text)
                .timestamp(raw.getPostTime() > 0 ? raw.getPostTime() : capturedAt)
                .capturedAt(capturedAt)
                .extras(raw.getExtras())
                .source(com.qsboy.antirecall.core.model.CaptureSource.NOTIFICATION)
                .confidence(1.0f)
                .parserVersion(config.getVersion())
                .appVersion(raw.getTargetAppVersion())
                .mediaRef(kind == MessageKind.IMAGE ? emptyToNull(raw.getLargeIconRef()) : null)
                .build());
        return envelopes;
    }

    private static ConversationType decideConversationType(ParserConfig config, String title,
                                                            Set<String> senders,
                                                            boolean groupConversation) {
        if (title == null || title.isEmpty()) {
            return ConversationType.UNKNOWN;
        }
        if (groupConversation || config.isGroupTitle(title)) {
            return ConversationType.GROUP;
        }
        if (senders.size() > 1 && !senders.contains(title)) {
            return ConversationType.GROUP;
        }
        return ConversationType.PRIVATE;
    }

    private long now(RawNotification raw) {
        return raw.getPostTime() > 0 ? raw.getPostTime() : clock.now();
    }

    private static String safeTitle(String value) {
        return value == null ? "" : value;
    }

    private static String firstNonBlank(String... values) {
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.trim().isEmpty()) {
                    return value.trim();
                }
            }
        }
        return "";
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
    }
}
