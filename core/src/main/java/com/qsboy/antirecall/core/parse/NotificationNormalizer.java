/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.model.CaptureSource;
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
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 通知归一化（方案 §5.3 / §6）：MessagingStyle 高置信度优先，标题/正文启发式兜底；
 * 精确规则未命中时回退 default 宽松规则并降置信度；多行正文按行拆分。
 */
public final class NotificationNormalizer {

    static final float VERSION_FALLBACK_FACTOR = 0.85f;
    static final float GENERIC_FALLBACK_FACTOR = 0.80f;
    static final float FUZZY_FALLBACK_FACTOR = 0.75f;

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

        ParserResolution resolution = registry.resolve(raw.getPackageName(), raw.getTargetAppVersion());
        ParserConfig config = resolution.getConfig();
        boolean parserFallback = !resolution.isSpecific();
        List<NormalizationEvent> events = new ArrayList<>();

        if (raw.isGroupSummary()) {
            // 折叠通知只做会话计数，绝不入库，避免与子通知双发重复（需求 30 / P1-4）。
            return new NormalizationResult(new ArrayList<>(), events,
                    true, false, false, parserFallback);
        }

        if (!config.isAllowedCategory(raw.getCategory())) {
            events.add(new NormalizationEvent(EventType.CATEGORY_IGNORED, raw.getPackageName(),
                    ConversationKeys.of(raw.getPackageName(), safeTitle(raw.getTitle())),
                    safeTitle(raw.getTitle()), "category=" + raw.getCategory(), now(raw),
                    raw.getTargetAppVersion()));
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

        if (!resolution.isVersionMatched()) {
            events.add(new NormalizationEvent(EventType.RULE_FALLBACK, raw.getPackageName(),
                    ConversationKeys.of(raw.getPackageName(), title), title,
                    "version_unmatched:" + safeVersion(raw.getTargetAppVersion()), now(raw),
                    raw.getTargetAppVersion()));
        }

        float baseConfidence = baseConfidence(resolution);
        List<MsgEnvelope> messages;
        if (!raw.getMessages().isEmpty()) {
            messages = fromMessagingStyle(raw, config, title, capturedAt, events, baseConfidence);
            if (messages.isEmpty() && hasBody(body)
                    && !config.isHiddenPlaceholder(body) && !config.isRecallText(body)) {
                // MessagingStyle 全被过滤时退回 TITLE/TEXT（含守卫）路径。
                messages = fromPlainText(raw, config, title, body, capturedAt, events, baseConfidence);
            }
        } else {
            messages = fromPlainText(raw, config, title, body, capturedAt, events, baseConfidence);
        }

        boolean fuzzyFallback = false;
        if (messages.isEmpty() && resolution.isSpecific() && hasBody(body)
                && !config.isHiddenPlaceholder(body) && !config.isRecallText(body)) {
            // 精确规则未命中 → 记录 PARSER_MISS 并尝试 default 通用规则（方案 §6 规则模糊回退）。
            events.add(new NormalizationEvent(EventType.PARSER_MISS, raw.getPackageName(),
                    ConversationKeys.of(raw.getPackageName(), title), title,
                    "specific_no_match", now(raw), raw.getTargetAppVersion()));
            ParserConfig generic = registry.getGeneric();
            if (generic != null && generic != config) {
                List<NormalizationEvent> fuzzyEvents = new ArrayList<>();
                String fuzzyTitle = generic.normalizeTitle(rawTitle);
                List<MsgEnvelope> fuzzy = parseWith(raw, generic, fuzzyTitle, body, capturedAt,
                        fuzzyEvents, FUZZY_FALLBACK_FACTOR);
                if (!fuzzy.isEmpty()) {
                    messages = fuzzy;
                    fuzzyFallback = true;
                    events.addAll(fuzzyEvents);
                    events.add(new NormalizationEvent(EventType.RULE_FALLBACK, raw.getPackageName(),
                            ConversationKeys.of(raw.getPackageName(), fuzzyTitle), fuzzyTitle,
                            "generic_fuzzy", now(raw), raw.getTargetAppVersion()));
                }
            }
        }

        if (parserFallback) {
            events.add(new NormalizationEvent(EventType.PARSER_FALLBACK, raw.getPackageName(),
                    messages.isEmpty() ? ConversationKeys.of(raw.getPackageName(), title)
                            : messages.get(0).getConversationKey(),
                    title, "no parser config", now(raw), raw.getTargetAppVersion()));
        }

        return new NormalizationResult(messages, events, false, false, false,
                parserFallback || fuzzyFallback);
    }

    private List<MsgEnvelope> parseWith(RawNotification raw, ParserConfig config, String title,
                                        String body, long capturedAt,
                                        List<NormalizationEvent> events, float confidence) {
        if (!raw.getMessages().isEmpty()) {
            List<MsgEnvelope> messages = fromMessagingStyle(raw, config, title, capturedAt,
                    events, confidence);
            if (!messages.isEmpty()) {
                return messages;
            }
        }
        return fromPlainText(raw, config, title, body, capturedAt, events, confidence);
    }

    private List<MsgEnvelope> fromMessagingStyle(RawNotification raw, ParserConfig config,
                                                 String title, long capturedAt,
                                                 List<NormalizationEvent> events,
                                                 float confidence) {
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
                String stripped = config.stripMessagePrefix(text);
                SenderSplit split = config.splitSender(stripped);
                if (split.matched()) {
                    senderName = split.getSenderName();
                    text = split.getBody();
                } else {
                    text = stripped;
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
                        conversationKey, conversationTitle, "hidden_placeholder", now(raw),
                        raw.getTargetAppVersion()));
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
            long effectiveTime = effectiveTimestamp(raw, rawMessage.getTimestamp(), capturedAt);

            envelopes.add(MsgEnvelope.builder()
                    .packageName(raw.getPackageName())
                    .notificationKey(raw.getKey())
                    .conversationKey(conversationKey)
                    .conversationTitle(conversationTitle)
                    .conversationType(conversationType)
                    .sender(sender)
                    .kind(kind)
                    .text(text)
                    .timestamp(effectiveTime)
                    .postTime(raw.getPostTime() > 0 ? raw.getPostTime() : effectiveTime)
                    .receivedAt(capturedAt)
                    .messageTimestamp(rawMessage.getTimestamp() > 0
                            ? rawMessage.getTimestamp() : effectiveTime)
                    .capturedAt(capturedAt)
                    .extras(raw.getExtras())
                    .source(CaptureSource.NOTIFICATION)
                    .confidence(confidence)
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
                                            List<NormalizationEvent> events, float confidence) {
        List<MsgEnvelope> envelopes = new ArrayList<>();
        if (body == null || body.trim().isEmpty()) {
            return envelopes;
        }

        String conversationTitle = title;
        String senderName = "";
        String text = config.stripMessagePrefix(body.trim());

        if (config.isHiddenPlaceholder(text)) {
            events.add(new NormalizationEvent(EventType.HIDDEN_CONTENT, raw.getPackageName(),
                    ConversationKeys.of(raw.getPackageName(), conversationTitle.isEmpty()
                            ? config.getDisplayName() : conversationTitle),
                    conversationTitle, "hidden_placeholder", now(raw), raw.getTargetAppVersion()));
            return envelopes;
        }

        SenderSplit split = config.splitSender(text);
        if (!split.matched() && config.requiresSenderPrefix()) {
            // 严格规则要求「发送者: 内容」，未命中交由上层触发 PARSER_MISS + 模糊回退。
            return envelopes;
        }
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
                    "hidden_placeholder", now(raw), raw.getTargetAppVersion()));
            return envelopes;
        }

        if (senderName.isEmpty()) {
            senderName = conversationTitle;
        }

        boolean selfSender = config.isSelfName(senderName);
        ConversationType conversationType = ConversationType.PRIVATE;
        boolean group = raw.isGroupConversation() || config.isGroupTitle(conversationTitle)
                || (split.matched() && !senderName.equals(conversationTitle) && !selfSender
                && config.isGroupBySender(conversationTitle, senderName));
        if (group) {
            conversationType = ConversationType.GROUP;
        }

        String conversationKey = ConversationKeys.of(raw.getPackageName(), conversationTitle);
        boolean self = config.isSelfName(senderName);
        SenderRef sender = SenderRef.of(
                ConversationKeys.senderKey(raw.getPackageName(), conversationKey, senderName),
                senderName, null, self);

        List<String> lines = splitLines(text);
        long effectiveTime = effectiveTimestamp(raw, 0L, capturedAt);
        for (String line : lines) {
            if (line.isEmpty()) {
                continue;
            }
            if (config.isHiddenPlaceholder(line)) {
                events.add(new NormalizationEvent(EventType.HIDDEN_CONTENT, raw.getPackageName(),
                        conversationKey, conversationTitle, "hidden_placeholder", now(raw),
                        raw.getTargetAppVersion()));
                continue;
            }
            MessageKind kind = config.inferKind(line, null, null);
            envelopes.add(MsgEnvelope.builder()
                    .packageName(raw.getPackageName())
                    .notificationKey(raw.getKey())
                    .conversationKey(conversationKey)
                    .conversationTitle(conversationTitle)
                    .conversationType(conversationType)
                    .sender(sender)
                    .kind(kind)
                    .text(line)
                    .timestamp(effectiveTime)
                    .postTime(raw.getPostTime() > 0 ? raw.getPostTime() : effectiveTime)
                    .receivedAt(capturedAt)
                    .messageTimestamp(effectiveTime)
                    .capturedAt(capturedAt)
                    .extras(raw.getExtras())
                    .source(CaptureSource.NOTIFICATION)
                    .confidence(confidence)
                    .parserVersion(config.getVersion())
                    .appVersion(raw.getTargetAppVersion())
                    .mediaRef(kind == MessageKind.IMAGE ? emptyToNull(raw.getLargeIconRef()) : null)
                    .build());
        }
        return envelopes;
    }

    /**
     * 方案 §5.3 原始时间优先级：postTime > MessagingStyle.Message.timestamp > 接收时刻。
     */
    private static long effectiveTimestamp(RawNotification raw, long messageTime, long capturedAt) {
        if (raw.getPostTime() > 0) {
            return raw.getPostTime();
        }
        if (messageTime > 0) {
            return messageTime;
        }
        return capturedAt;
    }

    private static List<String> splitLines(String text) {
        if (text == null || text.isEmpty()) {
            return Collections.emptyList();
        }
        String[] parts = text.split("\\r?\\n");
        List<String> lines = new ArrayList<>(parts.length);
        for (String part : parts) {
            String trimmed = part.trim();
            if (!trimmed.isEmpty()) {
                lines.add(trimmed);
            }
        }
        return lines;
    }

    private static float baseConfidence(ParserResolution resolution) {
        if (!resolution.isSpecific()) {
            return GENERIC_FALLBACK_FACTOR;
        }
        if (!resolution.isVersionMatched()) {
            return VERSION_FALLBACK_FACTOR;
        }
        return 1.0f;
    }

    private static boolean hasBody(String body) {
        return body != null && !body.trim().isEmpty();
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

    private static String safeVersion(String value) {
        return value == null || value.trim().isEmpty() ? "unknown" : value.trim();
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
