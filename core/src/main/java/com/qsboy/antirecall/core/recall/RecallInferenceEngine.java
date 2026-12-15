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
import java.util.EnumSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 撤回推理引擎（方案 §5.4）。
 *
 * <p>四路信号：
 * <ol>
 *   <li>A 通知更新：通知文本被替换为撤回文案（0.6）；</li>
 *   <li>B 通知移除：在撤回窗内被移除（0.3，单独为弱信号）；</li>
 *   <li>C 抓屏命中：无障碍读到「X撤回了一条消息」（0.6）；</li>
 *   <li>D 多设备同步：本地界面出现撤回文案（0.6，与 C 同权）。</li>
 * </ol>
 * score = Σsignals 加权 × sender 匹配系数(1.0/0.7) × 时间窗系数(1.0/0.8)；
 * ≥0.8 标已撤回，0.5–0.8 标疑似，&lt;0.5 只记事件。同一消息的多路信号可累加升级。
 */
public final class RecallInferenceEngine {

    private static final long CLOCK_SKEW_MS = 5_000L;
    private static final int EMITTED_LIMIT = 4_096;
    private static final int EVIDENCE_LIMIT = 4_096;

    private final ParserRegistry registry;
    private final RecallConfig config;
    private final Clock clock;

    private final Map<String, Active> activeByKey = new LinkedHashMap<>();
    private final Map<String, Active> latestByConversation = new LinkedHashMap<>();
    private final Map<String, List<MsgEnvelope>> recentByConversation = new LinkedHashMap<>();
    private final Map<String, ConversationInfo> conversationInfo = new LinkedHashMap<>();
    private final Map<String, Float> emitted = new LinkedHashMap<>();
    private final Map<String, Evidence> evidenceByMessage = new LinkedHashMap<>();

    private volatile float recalledThreshold;

    public RecallInferenceEngine(ParserRegistry registry, RecallConfig config, Clock clock) {
        this.registry = registry;
        this.config = config;
        this.clock = clock;
        this.recalledThreshold = AdaptiveRecallThreshold.clamp(config.getRecalledThreshold());
    }

    /**
     * 自适应阈值（方案 §6）：误报率升高后上调阈值，无需重启引擎。
     */
    public void setRecalledThreshold(float threshold) {
        this.recalledThreshold = AdaptiveRecallThreshold.clamp(threshold);
    }

    public float getRecalledThreshold() {
        return recalledThreshold;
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
                        RecallSignalType.NOTIFICATION_UPDATED);
                if (candidate != null) {
                    if (markEmitted(candidate)) {
                        out.add(candidate);
                    }
                    // 撤回通知仍留在通知栏：保留一条关联原消息的活跃上下文，
                    // 使后续通知移除信号 B 能在窗口内累加升级（方案 §5.4）。
                    MsgEnvelope recalled = findMessage(target.messages, candidate.getMessageDedupKey());
                    if (recalled != null) {
                        Active recallActive = new Active(raw.getKey(), raw.getPackageName(),
                                target.conversationKey, target.title, target.group, eventTime,
                                new ArrayList<>(Collections.singletonList(recalled)));
                        activeByKey.put(raw.getKey(), recallActive);
                        latestByConversation.put(target.conversationKey, recallActive);
                        trimActive();
                    }
                }
            } else {
                dropActive(raw.getKey());
            }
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
     * 通知被移除（信号 B）。仅当消息处于撤回窗内才会计分；
     * 用户手动划掉通知也会触发该回调，因此单独这条信号只有 0.3（弱）。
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
        RecallCandidate candidate = evaluate(message, RecallSignalType.NOTIFICATION_REMOVED,
                true, true, eventTime);
        return markEmitted(candidate)
                ? Collections.singletonList(candidate) : Collections.<RecallCandidate>emptyList();
    }

    /**
     * 信号 C（无障碍抓屏）/ 信号 D（多设备同步）。
     */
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
        if (notice.hasRecaller() || notice.isSelf()) {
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
        RecallSignalType type = signal.getType() == RecallSignalType.SYNC_TEXT
                ? RecallSignalType.SYNC_TEXT : RecallSignalType.ACCESSIBILITY_TEXT;
        RecallCandidate candidate = evaluate(target, type, senderMatch, withinWindow, eventTime);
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
        evidenceByMessage.clear();
    }

    /**
     * 以当前生效阈值重新评估已发出候选的状态（逻辑保留给调用方查询阈值变化）。
     */
    public synchronized void resetEmitted() {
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
                                           RecallSignalType signal) {
        if (target.messages.isEmpty()) {
            return null;
        }
        ParserConfig parser = registry.resolve(target.packageName);
        MsgEnvelope selected = null;
        boolean senderMatch;
        if (notice.hasRecaller() || notice.isSelf()) {
            for (int i = target.messages.size() - 1; i >= 0; i--) {
                MsgEnvelope message = target.messages.get(i);
                if (matchesRecaller(message, notice, parser)) {
                    selected = message;
                    break;
                }
            }
            if (selected == null) {
                return null;
            }
            senderMatch = true;
        } else {
            selected = target.messages.get(target.messages.size() - 1);
            // 撤回文案未携带发送者：无法确认 sender 匹配，按 0.7 系数处理。
            senderMatch = false;
        }

        long distance = eventTime - selected.getTimestamp();
        boolean withinWindow = distance >= -CLOCK_SKEW_MS
                && distance <= config.windowFor(target.group);
        return evaluate(selected, signal, senderMatch, withinWindow, eventTime);
    }

    private RecallCandidate evaluate(MsgEnvelope message, RecallSignalType signal,
                                     boolean senderMatch, boolean withinWindow, long eventTime) {
        Evidence evidence = evidenceByMessage.computeIfAbsent(message.getDedupKey(),
                key -> new Evidence());
        evidence.signals.add(signal);
        trimEvidence();

        List<RecallSignalType> signals = new ArrayList<>(evidence.signals);
        float score = RecallScorer.score(signals, senderMatch, withinWindow);
        RecallStatus status = statusOf(score);
        RecallReason reason = RecallScorer.primaryReason(signals);
        return new RecallCandidate(message.getDedupKey(), message.getPackageName(),
                message.getConversationKey(), message.getConversationTitle(),
                message.getSender().getName(), message.getText(), message.getTimestamp(),
                eventTime, score, reason, status, signals);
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
        return RecallScorer.status(confidence, recalledThreshold, config.getSuspectThreshold());
    }

    private static MsgEnvelope findMessage(List<MsgEnvelope> messages, String dedupKey) {
        if (messages == null || dedupKey == null) {
            return null;
        }
        for (MsgEnvelope message : messages) {
            if (dedupKey.equals(message.getDedupKey())) {
                return message;
            }
        }
        return null;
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

    private void trimEvidence() {
        while (evidenceByMessage.size() > EVIDENCE_LIMIT) {
            Iterator<Map.Entry<String, Evidence>> iterator = evidenceByMessage.entrySet().iterator();
            if (!iterator.hasNext()) {
                return;
            }
            iterator.next();
            iterator.remove();
        }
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

    private static final class Evidence {
        private final EnumSet<RecallSignalType> signals = EnumSet.noneOf(RecallSignalType.class);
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
