/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.RawNotification;
import com.qsboy.antirecall.core.parse.ConversationKeys;
import com.qsboy.antirecall.core.parse.ParserConfig;
import com.qsboy.antirecall.core.parse.ParserRegistry;
import com.qsboy.antirecall.core.time.Clock;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 撤回推断引擎（方案 §6.4）。
 *
 * <p>三条信号：
 * <ol>
 *   <li>同一通知被替换为撤回文案；</li>
 *   <li>通知在撤回窗口内被移除（弱信号，单独置信度 0.2）；</li>
 *   <li>无障碍聊天页出现「X撤回了一条消息」（增强路径）。</li>
 * </ol>
 * 置信度 = 文案命中 0.6 + 时间窗 0.2 + sender 匹配 0.2；>=0.8 标已撤回，>=0.5 标疑似。
 */
public final class RecallInferenceEngine {

    private static final float TEXT_HIT = 0.6f;
    private static final float TIME_HIT = 0.2f;
    private static final float SENDER_HIT = 0.2f;
    private static final float REMOVAL_HIT = 0.2f;
    private static final long CLOCK_SKEW_MS = 5_000L;
    private static final int EMITTED_LIMIT = 4_096;

    private final ParserRegistry registry;
    private final RecallConfig config;
    private final Clock clock;

    private final Map<String, Active> activeByKey = new LinkedHashMap<>();
    private final Map<String, Active> latestByConversation = new LinkedHashMap<>();
    private final Map<String, List<MsgEnvelope>> recentByConversation = new LinkedHashMap<>();
    private final Map<String, ConversationInfo> conversationInfo = new LinkedHashMap<>();
    private final Map<String, Float> emitted = new LinkedHashMap<>();

    public RecallInferenceEngine(ParserRegistry registry, RecallConfig config, Clock clock) {
        this.registry = registry;
        this.config = config;
        this.clock = clock;
    }

    public synchronized List<RecallCandidate> onNotificationPosted(RawNotification raw,
                                                                   List<MsgEnvelope> messages) {
        if (raw == null) {
            return Collections.emptyList();
        }
        ParserConfig parser = registry.resolve(raw.getPackageName());
        List<MsgEnvelope> safeMessages = messages == null
                ? Collections.emptyList() : messages;
        String title = parser.normalizeTitle(firstNonBlank(
                raw.getConversationTitle(), raw.getTitle(),
                safeMessages.isEmpty() ? "" : safeMessages.get(0).getConversationTitle()));
        String conversationKey = safeMessages.isEmpty()
                ? ConversationKeys.of(raw.getPackageName(), title)
                : safeMessages.get(0).getConversationKey();
        long eventTime = raw.getPostTime() > 0 ? raw.getPostTime() : clock.now();

        RecallNotice notice = RecallTextParser.parse(parser,
                firstNonBlank(raw.getBigText(), raw.getText(), raw.getSubText()));

        if (notice != null) {
            List<RecallCandidate> out = new ArrayList<>(1);
            Active target = activeByKey.get(raw.getKey());
            if (target == null) {
                target = latestByConversation.get(conversationKey);
            }
            if (target == null) {
                target = findByTitle(raw.getPackageName(), title);
            }
            if (target == null) {
                // 进程重启/通知先被移除时，用最近消息回填匹配（配合 seedRecentMessages）。
                List<MsgEnvelope> recent = recentByConversation.get(conversationKey);
                if (recent != null && !recent.isEmpty()) {
                    boolean group = parser.isGroupTitle(title);
                    for (MsgEnvelope message : recent) {
                        if (message.getConversationType() == ConversationType.GROUP) {
                            group = true;
                            break;
                        }
                    }
                    target = new Active(raw.getKey(), raw.getPackageName(), conversationKey,
                            title, group, eventTime, new ArrayList<>(recent));
                }
            }
            if (target != null) {
                RecallCandidate candidate = buildCandidate(target, notice, eventTime,
                        RecallReason.NOTIFICATION_UPDATED);
                if (candidate != null && markEmitted(candidate)) {
                    out.add(candidate);
                }
            }
            dropActive(raw.getKey());
            return out;
        }

        if (!safeMessages.isEmpty()) {
            boolean group = parser.isGroupTitle(title);
            for (MsgEnvelope message : safeMessages) {
                if (message.getConversationType() == ConversationType.GROUP) {
                    group = true;
                    break;
                }
            }
            Active active = new Active(raw.getKey(), raw.getPackageName(), conversationKey,
                    title, group, eventTime, new ArrayList<>(safeMessages));
            activeByKey.put(raw.getKey(), active);
            latestByConversation.put(conversationKey, active);
            addRecent(safeMessages);
            trimActive();
        }
        return Collections.emptyList();
    }

    /**
     * 通知被移除。注意：用户手动划掉通知也会触发该回调，因此单独这条信号只给 0.2（弱）。
     */
    public synchronized List<RecallCandidate> onNotificationRemoved(String notificationKey,
                                                                    long removedAt) {
        Active active = dropActive(notificationKey);
        if (active == null || active.messages.isEmpty()) {
            return Collections.emptyList();
        }
        long eventTime = removedAt > 0 ? removedAt : clock.now();
        MsgEnvelope message = active.messages.get(active.messages.size() - 1);
        // 窗口以「通知出现时间」为准：MessagingStyle 里的原消息时间可能很早。
        long distance = eventTime - active.postTime;
        long window = config.windowFor(active.group);
        if (distance < -CLOCK_SKEW_MS || distance > window) {
            return Collections.emptyList();
        }
        RecallCandidate candidate = new RecallCandidate(
                message.getDedupKey(), message.getPackageName(), message.getConversationKey(),
                message.getConversationTitle(), message.getSender().getName(), message.getText(),
                message.getTimestamp(), eventTime, REMOVAL_HIT,
                RecallReason.NOTIFICATION_REMOVED,
                statusOf(REMOVAL_HIT));
        return markEmitted(candidate)
                ? Collections.singletonList(candidate) : Collections.<RecallCandidate>emptyList();
    }

    public synchronized List<RecallCandidate> onAccessibilitySignal(RecallSignal signal) {
        if (signal == null || signal.getPackageName() == null) {
            return Collections.emptyList();
        }
        ParserConfig parser = registry.resolve(signal.getPackageName());
        RecallNotice notice = RecallTextParser.parse(parser, signal.getText());
        if (notice == null) {
            return Collections.emptyList();
        }
        String title = parser.normalizeTitle(signal.getConversationTitle());
        String conversationKey = ConversationKeys.of(signal.getPackageName(), title);
        List<MsgEnvelope> recent = recentByConversation.get(conversationKey);
        if (recent == null || recent.isEmpty()) {
            return Collections.emptyList();
        }

        long eventTime = signal.getEventTime() > 0 ? signal.getEventTime() : clock.now();
        boolean group = parser.isGroupTitle(title);
        long window = config.windowFor(group);

        MsgEnvelope target = null;
        boolean senderMatch = false;
        if (notice.hasRecaller()) {
            for (int i = recent.size() - 1; i >= 0; i--) {
                MsgEnvelope message = recent.get(i);
                if (matchesRecaller(message, notice, parser)) {
                    target = message;
                    senderMatch = true;
                    break;
                }
            }
            if (target == null) {
                // 群昵称/备注与通知 sender 不一致时无法可靠匹配，宁可不标记。
                return Collections.emptyList();
            }
        } else {
            target = recent.get(recent.size() - 1);
        }

        long distance = eventTime - target.getTimestamp();
        boolean withinWindow = distance >= -CLOCK_SKEW_MS && distance <= window;
        float confidence = TEXT_HIT + (withinWindow ? TIME_HIT : 0f) + (senderMatch ? SENDER_HIT : 0f);
        RecallCandidate candidate = new RecallCandidate(
                target.getDedupKey(), target.getPackageName(), target.getConversationKey(),
                target.getConversationTitle(), target.getSender().getName(), target.getText(),
                target.getTimestamp(), eventTime, confidence,
                RecallReason.ACCESSIBILITY_TEXT, statusOf(confidence));
        return markEmitted(candidate)
                ? Collections.singletonList(candidate) : Collections.<RecallCandidate>emptyList();
    }

    /**
     * 服务重连后可由 App 从数据库回填最近消息，提升无障碍撤回匹配率。
     */
    public synchronized void seedRecentMessages(List<MsgEnvelope> messages) {
        if (messages != null && !messages.isEmpty()) {
            addRecent(messages);
        }
    }

    public synchronized void reset() {
        activeByKey.clear();
        latestByConversation.clear();
        recentByConversation.clear();
        conversationInfo.clear();
        emitted.clear();
    }

    /**
     * 无障碍服务只能拿到包名，用最近一次通知的会话标题作为撤回匹配的会话维度。
     */
    public synchronized String latestConversationTitle(String packageName) {
        if (packageName == null) {
            return null;
        }
        ConversationInfo best = null;
        for (ConversationInfo info : conversationInfo.values()) {
            if (!packageName.equals(info.packageName)) {
                continue;
            }
            if (best == null || info.lastAt > best.lastAt) {
                best = info;
            }
        }
        return best == null ? null : best.title;
    }

    private RecallCandidate buildCandidate(Active target, RecallNotice notice, long eventTime,
                                           RecallReason reason) {
        if (target.messages.isEmpty()) {
            return null;
        }
        ParserConfig parser = registry.resolve(target.packageName);
        MsgEnvelope selected = null;
        boolean senderMatch = false;
        if (notice.hasRecaller()) {
            for (int i = target.messages.size() - 1; i >= 0; i--) {
                MsgEnvelope message = target.messages.get(i);
                if (matchesRecaller(message, notice, parser)) {
                    selected = message;
                    senderMatch = true;
                    break;
                }
            }
            if (selected == null) {
                return null;
            }
        } else {
            selected = target.messages.get(target.messages.size() - 1);
        }

        long distance = eventTime - selected.getTimestamp();
        boolean withinWindow = distance >= -CLOCK_SKEW_MS
                && distance <= config.windowFor(target.group);
        float confidence = TEXT_HIT + (withinWindow ? TIME_HIT : 0f) + (senderMatch ? SENDER_HIT : 0f);
        return new RecallCandidate(selected.getDedupKey(), selected.getPackageName(),
                selected.getConversationKey(), selected.getConversationTitle(),
                selected.getSender().getName(), selected.getText(), selected.getTimestamp(),
                eventTime, confidence, reason, statusOf(confidence));
    }

    private static boolean matchesRecaller(MsgEnvelope message, RecallNotice notice,
                                           ParserConfig parser) {
        String sender = message.getSender().getName();
        String recaller = notice.getRecallerName();
        if (notice.isSelf()) {
            return message.getSender().isSelf() || parser.isSelfName(sender)
                    || (!recaller.isEmpty() && namesEqual(sender, recaller));
        }
        return !recaller.isEmpty() && namesEqual(sender, recaller);
    }

    private static boolean namesEqual(String left, String right) {
        return left != null && right != null && left.trim().equalsIgnoreCase(right.trim());
    }

    private RecallStatus statusOf(float confidence) {
        if (confidence >= config.getRecalledThreshold()) {
            return RecallStatus.RECALLED;
        }
        if (confidence >= config.getSuspectThreshold()) {
            return RecallStatus.SUSPECTED;
        }
        return RecallStatus.WEAK;
    }

    private Active dropActive(String key) {
        Active removed = activeByKey.remove(key);
        if (removed != null) {
            Active latest = latestByConversation.get(removed.conversationKey);
            if (latest == removed) {
                latestByConversation.remove(removed.conversationKey);
            }
        }
        return removed;
    }

    private Active findByTitle(String packageName, String title) {
        for (Active active : latestByConversation.values()) {
            if (active.packageName.equals(packageName) && active.title.equals(title)) {
                return active;
            }
        }
        return null;
    }

    private void addRecent(List<MsgEnvelope> messages) {
        for (MsgEnvelope message : messages) {
            List<MsgEnvelope> list = recentByConversation.computeIfAbsent(
                    message.getConversationKey(), key -> new ArrayList<>());
            boolean duplicate = false;
            for (MsgEnvelope existing : list) {
                if (existing.getDedupKey().equals(message.getDedupKey())) {
                    duplicate = true;
                    break;
                }
            }
            if (!duplicate) {
                list.add(message);
            }
            list.sort((left, right) -> Long.compare(left.getTimestamp(), right.getTimestamp()));
            while (list.size() > config.getMaxRecentPerConversation()) {
                list.remove(0);
            }
            ConversationInfo info = conversationInfo.get(message.getConversationKey());
            if (info == null) {
                info = new ConversationInfo(message.getPackageName(), message.getConversationTitle());
                conversationInfo.put(message.getConversationKey(), info);
            }
            info.lastAt = Math.max(info.lastAt, message.getTimestamp());
        }
    }

    private boolean markEmitted(RecallCandidate candidate) {
        String key = candidate.getMessageDedupKey();
        Float previous = emitted.get(key);
        // 允许「弱信号 -> 强信号」升级；相同或更低置信度不重复上报。
        if (previous != null && candidate.getConfidence() <= previous + 0.0001f) {
            return false;
        }
        emitted.put(key, candidate.getConfidence());
        if (emitted.size() > EMITTED_LIMIT) {
            Iterator<String> iterator = emitted.keySet().iterator();
            if (iterator.hasNext()) {
                iterator.next();
                iterator.remove();
            }
        }
        return true;
    }

    private void trimActive() {
        while (activeByKey.size() > config.getMaxActiveNotifications()) {
            Iterator<Map.Entry<String, Active>> iterator = activeByKey.entrySet().iterator();
            if (!iterator.hasNext()) {
                return;
            }
            Map.Entry<String, Active> eldest = iterator.next();
            iterator.remove();
            Active latest = latestByConversation.get(eldest.getValue().conversationKey);
            if (latest == eldest.getValue()) {
                latestByConversation.remove(eldest.getValue().conversationKey);
            }
        }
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

    private static final class Active {
        private final String key;
        private final String packageName;
        private final String conversationKey;
        private final String title;
        private final boolean group;
        private final long postTime;
        private final List<MsgEnvelope> messages;

        private Active(String key, String packageName, String conversationKey, String title,
                       boolean group, long postTime, List<MsgEnvelope> messages) {
            this.key = key;
            this.packageName = packageName;
            this.conversationKey = conversationKey;
            this.title = title;
            this.group = group;
            this.postTime = postTime;
            this.messages = messages;
        }
    }

    private static final class ConversationInfo {
        private final String packageName;
        private final String title;
        private long lastAt;

        private ConversationInfo(String packageName, String title) {
            this.packageName = packageName;
            this.title = title;
        }
    }
}
