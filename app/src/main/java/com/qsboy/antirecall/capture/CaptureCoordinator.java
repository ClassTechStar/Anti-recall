/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.Icon;
import android.util.Log;

import com.qsboy.antirecall.core.filter.CaptureFilterPolicy;
import com.qsboy.antirecall.core.filter.FilterDecision;
import com.qsboy.antirecall.core.media.MediaExtensions;
import com.qsboy.antirecall.core.media.MediaFileInfo;
import com.qsboy.antirecall.core.model.EventType;
import com.qsboy.antirecall.core.model.MediaState;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;
import com.qsboy.antirecall.core.model.RawNotification;
import com.qsboy.antirecall.core.parse.NotificationNormalizer;
import com.qsboy.antirecall.core.parse.NormalizationResult;
import com.qsboy.antirecall.core.parse.ParserConfig;
import com.qsboy.antirecall.core.parse.ParserRegistry;
import com.qsboy.antirecall.core.privacy.LogRedactor;
import com.qsboy.antirecall.core.recall.RecallCandidate;
import com.qsboy.antirecall.core.recall.RecallConfig;
import com.qsboy.antirecall.core.recall.RecallInferenceEngine;
import com.qsboy.antirecall.core.recall.RecallSignal;
import com.qsboy.antirecall.core.recall.RecallStatus;
import com.qsboy.antirecall.core.time.Clock;
import com.qsboy.antirecall.data.MessageBatchWriter;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.RuleSetRepository;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.media.MediaScanner;
import com.qsboy.antirecall.media.MediaStoreHelper;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;

/**
 * 把三条捕获路径汇入同一管线：规则路由 -> Normalizer -> Filter -> BatchStore -> RecallInference。
 * 所有耗时操作都在单线程 IO executor 上，主线程只做通知字段提取。
 */
public final class CaptureCoordinator {

    private static final String TAG = "Capture";
    private static final int PENDING_LIMIT = 500;
    private static final long PENDING_TTL_MS = 24L * 60 * 60 * 1000;
    private static final int PARSER_MISS_STREAK_LIMIT = 20;

    private final Context context;
    private final MessageRepository repository;
    private final SettingsRepository settings;
    private final MediaStoreHelper mediaStore;
    private final MediaScanner mediaScanner;
    private final ExecutorService executor;
    private final RuleSetRepository ruleSetRepository;
    private final MessageBatchWriter batchWriter;

    private volatile ParserRegistry registry;
    private volatile NotificationNormalizer normalizer;
    private volatile RecallInferenceEngine engine;
    private boolean rulesLoaded;
    private final LinkedHashMap<String, PendingMessage> pending = new LinkedHashMap<>();
    private final Map<String, Integer> parserMissStreak = new HashMap<>();

    private volatile boolean seeded;

    public CaptureCoordinator(Context context, MessageRepository repository,
                              SettingsRepository settings, MediaStoreHelper mediaStore,
                              MediaScanner mediaScanner, ExecutorService executor,
                              RuleSetRepository ruleSetRepository, MessageBatchWriter batchWriter) {
        this.context = context.getApplicationContext();
        this.repository = repository;
        this.settings = settings;
        this.mediaStore = mediaStore;
        this.mediaScanner = mediaScanner;
        this.executor = executor;
        this.ruleSetRepository = ruleSetRepository;
        this.batchWriter = batchWriter;
        ParserRegistry defaults = loadRegistry();
        this.registry = defaults;
        this.normalizer = new NotificationNormalizer(defaults, Clock.SYSTEM);
        this.engine = createEngine(defaults);
    }

    public void post(NotificationSnapshot snapshot) {
        if (snapshot == null) {
            return;
        }
        executor.execute(() -> handlePosted(snapshot));
    }

    public void onNotificationRemoved(String notificationKey) {
        if (notificationKey == null) {
            return;
        }
        executor.execute(() -> handleRemoved(notificationKey));
    }

    public void accessibilityRecall(String packageName, String recallText) {
        if (!CaptureTargets.isTarget(packageName) || recallText == null) {
            return;
        }
        executor.execute(() -> handleAccessibility(packageName, recallText));
    }

    public void ensureSeeded() {
        executor.execute(this::ensureReady);
    }

    /**
     * 规则包导入/回滚后重载解析规则（保持当前阈值，重置撤回引擎上下文）。
     */
    public void reloadRules() {
        executor.execute(() -> {
            batchWriter.flushNow();
            rulesLoaded = false;
            seeded = false;
            loadActiveRules();
            seedOnce();
        });
    }

    /**
     * 自适应阈值变更后同步到撤回引擎。
     */
    public void refreshRecallThreshold() {
        RecallInferenceEngine current = engine;
        if (current != null) {
            current.setRecalledThreshold(settings.getRecallThreshold());
        }
    }

    public int parserMissStreak(String packageName) {
        synchronized (parserMissStreak) {
            Integer value = parserMissStreak.get(packageName);
            return value == null ? 0 : value;
        }
    }

    private RecallInferenceEngine createEngine(ParserRegistry parserRegistry) {
        RecallConfig config = RecallConfig.builder()
                .recalledThreshold(settings.getRecallThreshold())
                .build();
        return new RecallInferenceEngine(parserRegistry, config, Clock.SYSTEM);
    }

    private void ensureReady() {
        if (!rulesLoaded) {
            loadActiveRules();
        }
        seedOnce();
    }

    private void loadActiveRules() {
        try {
            ParserRegistry base = loadRegistry();
            List<ParserConfig> overrides = ruleSetRepository == null
                    ? java.util.Collections.emptyList() : ruleSetRepository.activeConfigs();
            ParserRegistry next = overrides.isEmpty() ? base : base.withOverrides(overrides);
            this.registry = next;
            this.normalizer = new NotificationNormalizer(next, Clock.SYSTEM);
            this.engine = createEngine(next);
            this.seeded = false;
        } catch (Exception e) {
            Log.w(TAG, "rule load failed, use builtin: " + e.getClass().getSimpleName());
        } finally {
            rulesLoaded = true;
        }
    }

    private void seedOnce() {
        if (seeded) {
            return;
        }
        try {
            engine.seedRecentMessages(repository.loadRecentEnvelopes(200));
        } catch (Exception e) {
            Log.w(TAG, "seed failed: " + e.getClass().getSimpleName());
        } finally {
            seeded = true;
        }
    }

    private void handlePosted(NotificationSnapshot snapshot) {
        RawNotification raw = snapshot.getRaw();
        if (raw == null || !CaptureTargets.isTarget(raw.getPackageName())) {
            return;
        }
        ensureReady();

        NormalizationResult result;
        try {
            result = normalizer.normalize(raw);
        } catch (Exception e) {
            repository.recordEvent(EventType.CAPTURE_FAILED.name(), raw.getPackageName(), null,
                    raw.getTitle(), "normalize:" + e.getClass().getSimpleName(),
                    System.currentTimeMillis(), raw.getTargetAppVersion());
            return;
        }

        for (NormalizationEvent event : result.getEvents()) {
            repository.recordEvent(event);
        }
        trackParserMisses(raw, result);

        CaptureFilterPolicy policy = new CaptureFilterPolicy(settings.buildFilter());
        MediaContext mediaContext = new MediaContext();
        List<MsgEnvelope> captured = new ArrayList<>();

        for (MsgEnvelope message : result.getMessages()) {
            FilterDecision decision = policy.evaluate(message);
            if (!decision.isStore()) {
                repository.recordEvent(EventType.CAPTURE_DROPPED.name(), message.getPackageName(),
                        message.getConversationKey(), message.getConversationTitle(),
                        decision.getReason(), System.currentTimeMillis(),
                        message.getAppVersion());
                continue;
            }
            MsgEnvelope enriched;
            try {
                enriched = attachMedia(snapshot, message, mediaContext);
            } catch (Exception e) {
                repository.recordEvent(EventType.MEDIA_UNAVAILABLE.name(), message.getPackageName(),
                        message.getConversationKey(), message.getConversationTitle(),
                        e.getClass().getSimpleName(), System.currentTimeMillis(),
                        message.getAppVersion());
                enriched = message.toBuilder().mediaRef(null)
                        .mediaState(MediaState.MISSING).build();
            }
            try {
                if (settings.isOnlyRecalled()) {
                    rememberPending(enriched);
                } else {
                    batchWriter.enqueue(enriched);
                }
            } catch (Exception e) {
                repository.recordEvent(EventType.CAPTURE_FAILED.name(), message.getPackageName(),
                        message.getConversationKey(), message.getConversationTitle(),
                        "insert:" + e.getClass().getSimpleName(), System.currentTimeMillis(),
                        message.getAppVersion());
            }
            // 即使入库失败/去重，也要交给撤回引擎维护活跃通知上下文。
            captured.add(enriched);
        }

        try {
            applyCandidates(engine.onNotificationPosted(raw, captured));
        } catch (Exception e) {
            Log.w(TAG, "recall inference failed: " + e.getClass().getSimpleName());
        }
    }

    /**
     * 连续 PARSER_MISS 计数（方案 §6）：达到 20 条记录事件并标记需要检查规则包更新。
     */
    private void trackParserMisses(RawNotification raw, NormalizationResult result) {
        boolean miss = false;
        for (NormalizationEvent event : result.getEvents()) {
            if (event.getType() == EventType.PARSER_MISS) {
                miss = true;
                break;
            }
        }
        if (!miss) {
            if (!result.getMessages().isEmpty()) {
                synchronized (parserMissStreak) {
                    parserMissStreak.put(raw.getPackageName(), 0);
                }
            }
            return;
        }
        int streak;
        synchronized (parserMissStreak) {
            Integer previous = parserMissStreak.get(raw.getPackageName());
            streak = (previous == null ? 0 : previous) + 1;
            parserMissStreak.put(raw.getPackageName(), streak);
        }
        if (streak >= PARSER_MISS_STREAK_LIMIT) {
            synchronized (parserMissStreak) {
                parserMissStreak.put(raw.getPackageName(), 0);
            }
            settings.setRuleCheckDue(true);
            repository.recordEvent(EventType.RULE_CHECK_TRIGGERED.name(), raw.getPackageName(),
                    null, null, "consecutive_parser_miss=" + streak,
                    System.currentTimeMillis(), raw.getTargetAppVersion());
        }
    }

    private void handleRemoved(String notificationKey) {
        ensureReady();
        try {
            applyCandidates(engine.onNotificationRemoved(notificationKey, System.currentTimeMillis()));
        } catch (Exception e) {
            Log.w(TAG, "removal inference failed: " + e.getClass().getSimpleName());
        }
    }

    private void handleAccessibility(String packageName, String recallText) {
        ensureReady();
        try {
            String conversationTitle = engine.latestConversationTitle(packageName);
            if (conversationTitle == null || conversationTitle.isEmpty()) {
                return;
            }
            RecallSignal signal = new RecallSignal(packageName, conversationTitle,
                    recallText, System.currentTimeMillis());
            applyCandidates(engine.onAccessibilitySignal(signal));
        } catch (Exception e) {
            Log.w(TAG, "accessibility inference failed: " + e.getClass().getSimpleName());
        }
    }

    private void applyCandidates(List<RecallCandidate> candidates) {
        if (candidates == null || candidates.isEmpty()) {
            return;
        }
        // 撤回记录可能引用刚入队消息，先刷新批量写队列保证外键/去重键可查。
        batchWriter.flushNow();
        for (RecallCandidate candidate : candidates) {
            try {
                if (candidate.getStatus() == RecallStatus.WEAK
                        && !settings.isRemovalSuspectsEnabled()) {
                    continue;
                }
                if (settings.isOnlyRecalled() && candidate.getStatus() != RecallStatus.WEAK) {
                    // 只存撤回模式：消息此前只在内存 pending 中，命中撤回后才落盘。
                    MsgEnvelope pendingMessage = pending.get(candidate.getMessageDedupKey()) == null
                            ? null : pending.get(candidate.getMessageDedupKey()).envelope;
                    if (pendingMessage != null) {
                        repository.insert(pendingMessage);
                        // 已落库，媒体文件现在由 media 表引用，不能按 pending 清理。
                        pending.remove(candidate.getMessageDedupKey());
                    }
                }
                repository.applyRecall(candidate);
                if (candidate.getStatus() == RecallStatus.RECALLED) {
                    settings.recordRecallDecision();
                    RecallInferenceEngine current = engine;
                    if (current != null) {
                        current.setRecalledThreshold(settings.getRecallThreshold());
                    }
                    CaptureNotifications.postRecall(context, candidate);
                }
            } catch (Exception e) {
                Log.w(TAG, "apply recall failed: " + e.getClass().getSimpleName()
                        + " " + LogRedactor.describe(candidate.getPreviewText()));
            }
        }
    }

    /**
     * 关闭「只存撤回」时，把内存中尚未撤回的消息补写入库。
     */
    public void flushPending() {
        executor.execute(() -> {
            for (PendingMessage message : pending.values()) {
                try {
                    repository.insert(message.envelope);
                } catch (Exception e) {
                    Log.w(TAG, "flush pending failed: " + e.getClass().getSimpleName());
                }
            }
            pending.clear();
        });
    }

    public void clearPending() {
        executor.execute(() -> {
            List<MsgEnvelope> messages = new ArrayList<>();
            for (PendingMessage message : pending.values()) {
                messages.add(message.envelope);
            }
            pending.clear();
            for (MsgEnvelope message : messages) {
                deletePendingMedia(message);
            }
        });
    }

    private void rememberPending(MsgEnvelope message) {
        long now = System.currentTimeMillis();
        PendingMessage previous = pending.put(message.getDedupKey(),
                new PendingMessage(message, now));
        if (previous != null && !sameMedia(previous.envelope, message)) {
            deletePendingMedia(previous.envelope);
        }
        while (pending.size() > PENDING_LIMIT) {
            Iterator<Map.Entry<String, PendingMessage>> iterator = pending.entrySet().iterator();
            if (!iterator.hasNext()) {
                break;
            }
            PendingMessage removed = iterator.next().getValue();
            iterator.remove();
            deletePendingMedia(removed.envelope);
        }
        Iterator<Map.Entry<String, PendingMessage>> iterator = pending.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<String, PendingMessage> entry = iterator.next();
            if (now - entry.getValue().createdAt > PENDING_TTL_MS) {
                iterator.remove();
                deletePendingMedia(entry.getValue().envelope);
            } else {
                break;
            }
        }
    }

    private static boolean sameMedia(MsgEnvelope left, MsgEnvelope right) {
        String leftPath = left.getMediaRef();
        String rightPath = right.getMediaRef();
        return leftPath == null ? rightPath == null : leftPath.equals(rightPath);
    }

    /**
     * 只存撤回模式下，被淘汰/清除的待写消息对应的媒体文件需要回收；
     * 若其他 pending 或数据库仍引用同一路径，则保留。
     */
    private void deletePendingMedia(MsgEnvelope message) {
        String path = message.getMediaRef();
        if (path == null || !mediaStore.isManagedPath(path)) {
            return;
        }
        for (PendingMessage other : pending.values()) {
            if (path.equals(other.envelope.getMediaRef())) {
                return;
            }
        }
        if (!repository.isMediaPathReferenced(path)) {
            mediaStore.deleteQuietly(path);
        }
    }

    private MsgEnvelope attachMedia(NotificationSnapshot snapshot, MsgEnvelope message,
                                    MediaContext mediaContext) {
        if (!settings.isMediaCaptureEnabled()) {
            return message.getMediaRef() == null ? message : message.toBuilder().mediaRef(null).build();
        }

        boolean mediaKind = MediaExtensions.isMediaKind(message.getKind());
        String ref = message.getMediaRef();
        if (ref != null && !ref.isEmpty()) {
            if (mediaStore.isManagedPath(ref)) {
                return message;
            }
            MediaStoreHelper.SavedMedia saved = mediaStore.saveRef(ref, message.getMediaMime());
            if (saved != null) {
                return message.toBuilder()
                        .mediaRef(saved.getPath())
                        .mediaMime(saved.getMime())
                        .mediaState(MediaState.OK)
                        .build();
            }
            repository.recordEvent(EventType.MEDIA_UNAVAILABLE.name(), message.getPackageName(),
                    message.getConversationKey(), message.getConversationTitle(),
                    "unreadable_ref", System.currentTimeMillis(), message.getAppVersion());
            return message.toBuilder().mediaRef(null)
                    .mediaState(mediaKind ? MediaState.MISSING : null).build();
        }

        if (message.getKind() == MessageKind.IMAGE) {
            MediaStoreHelper.SavedMedia icon = saveLargeIcon(snapshot, mediaContext);
            if (icon != null) {
                return message.toBuilder().mediaRef(icon.getPath())
                        .mediaMime(icon.getMime()).mediaState(MediaState.OK).build();
            }
        }

        // 路径②：用户显式授予「所有文件访问」后，按 mtime 关联目标 App 缓存文件。
        if (settings.isMediaScanEnabled() && mediaKind) {
            long now = System.currentTimeMillis();
            long targetTime = message.getTimestamp() > 0 ? message.getTimestamp() : now;
            if (Math.abs(now - targetTime) <= 10L * 60 * 1000) {
                MediaFileInfo candidate = mediaScanner.find(message.getPackageName(),
                        message.getKind(), targetTime);
                if (candidate != null) {
                    MediaStoreHelper.SavedMedia saved = mediaStore.saveRef(candidate.getPath(), null);
                    if (saved != null) {
                        return message.toBuilder()
                                .mediaRef(saved.getPath())
                                .mediaMime(saved.getMime())
                                .mediaState(MediaState.OK)
                                .build();
                    }
                }
                repository.recordEvent(EventType.MEDIA_UNAVAILABLE.name(),
                        message.getPackageName(), message.getConversationKey(),
                        message.getConversationTitle(), "scan_no_match",
                        System.currentTimeMillis(), message.getAppVersion());
            }
        }
        if (mediaKind) {
            return message.toBuilder().mediaState(MediaState.MISSING).build();
        }
        return message;
    }

    private MediaStoreHelper.SavedMedia saveLargeIcon(NotificationSnapshot snapshot,
                                                      MediaContext mediaContext) {
        if (mediaContext.iconTried) {
            return mediaContext.icon;
        }
        mediaContext.iconTried = true;
        Icon icon = snapshot.getLargeIcon();
        if (icon == null) {
            return null;
        }
        try {
            Drawable drawable = icon.loadDrawable(context);
            Bitmap bitmap = toBitmap(drawable);
            if (bitmap != null) {
                mediaContext.icon = mediaStore.saveBitmap(bitmap, "image/png");
                bitmap.recycle();
            }
        } catch (Exception e) {
            Log.w(TAG, "large icon failed: " + e.getClass().getSimpleName());
        }
        return mediaContext.icon;
    }

    private static Bitmap toBitmap(Drawable drawable) {
        if (drawable == null) {
            return null;
        }
        if (drawable instanceof BitmapDrawable) {
            Bitmap bitmap = ((BitmapDrawable) drawable).getBitmap();
            return bitmap == null ? null : bitmap.copy(Bitmap.Config.ARGB_8888, false);
        }
        int width = drawable.getIntrinsicWidth();
        int height = drawable.getIntrinsicHeight();
        if (width <= 0 || height <= 0) {
            width = 256;
            height = 256;
        }
        float ratio = Math.min(1f, 512f / Math.max(width, height));
        width = Math.max(1, (int) (width * ratio));
        height = Math.max(1, (int) (height * ratio));
        Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        drawable.setBounds(0, 0, width, height);
        drawable.draw(canvas);
        return bitmap;
    }

    private static ParserRegistry loadRegistry() {
        try {
            return ParserRegistry.loadDefaults();
        } catch (IOException e) {
            throw new IllegalStateException("内置解析规则加载失败", e);
        }
    }

    private static final class MediaContext {
        private boolean iconTried;
        private MediaStoreHelper.SavedMedia icon;
    }

    private static final class PendingMessage {
        private final MsgEnvelope envelope;
        private final long createdAt;

        private PendingMessage(MsgEnvelope envelope, long createdAt) {
            this.envelope = envelope;
            this.createdAt = createdAt;
        }
    }
}
