/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;
import android.database.Cursor;
import android.util.Log;

import androidx.lifecycle.LiveData;
import androidx.sqlite.db.SimpleSQLiteQuery;
import androidx.sqlite.db.SupportSQLiteDatabase;

import com.qsboy.antirecall.core.model.CaptureSource;
import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.MediaState;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;
import com.qsboy.antirecall.core.model.SenderRef;
import com.qsboy.antirecall.core.parse.TextNormalizer;
import com.qsboy.antirecall.core.recall.RecallCandidate;
import com.qsboy.antirecall.core.recall.RecallReason;
import com.qsboy.antirecall.core.search.Pinyin;
import com.qsboy.antirecall.core.search.SearchTokenizer;
import com.qsboy.antirecall.data.dao.ConversationDao;
import com.qsboy.antirecall.data.dao.EventDao;
import com.qsboy.antirecall.data.dao.MediaDao;
import com.qsboy.antirecall.data.dao.MessageDao;
import com.qsboy.antirecall.data.dao.RecallDao;
import com.qsboy.antirecall.data.dao.SenderDao;
import com.qsboy.antirecall.data.entity.ConversationEntity;
import com.qsboy.antirecall.data.entity.EventEntity;
import com.qsboy.antirecall.data.entity.MediaEntity;
import com.qsboy.antirecall.data.entity.MessageEntity;
import com.qsboy.antirecall.data.entity.RecallEntity;
import com.qsboy.antirecall.data.entity.SenderEntity;
import com.qsboy.antirecall.data.model.ArchiveMessageRow;
import com.qsboy.antirecall.data.model.ConversationRow;
import com.qsboy.antirecall.data.model.CountRow;
import com.qsboy.antirecall.data.model.MediaRow;
import com.qsboy.antirecall.data.model.MessageRow;
import com.qsboy.antirecall.data.model.RecallRow;
import com.qsboy.antirecall.data.model.RecentMessageRow;
import com.qsboy.antirecall.data.model.SearchRow;
import com.qsboy.antirecall.media.MediaStoreHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.List;

public final class MessageRepository {

    private static final String TAG = "Repository";
    private static final long DAY_MS = 24L * 60 * 60 * 1000;
    private static final long EVENT_DEDUP_WINDOW_MS = 60L * 60 * 1000;
    private static final long NEAR_DUPLICATE_WINDOW_MS = 10_000L;

    private final Context context;
    private final AppDatabase database;
    private final MediaStoreHelper mediaStore;
    private final SettingsRepository settings;

    private final ConversationDao conversationDao;
    private final SenderDao senderDao;
    private final MessageDao messageDao;
    private final MediaDao mediaDao;
    private final RecallDao recallDao;
    private final EventDao eventDao;

    private final Object ftsLock = new Object();
    private boolean ftsChecked;
    private boolean ftsAvailable;

    public MessageRepository(Context context, AppDatabase database,
                             MediaStoreHelper mediaStore, SettingsRepository settings) {
        this.context = context.getApplicationContext();
        this.database = database;
        this.mediaStore = mediaStore;
        this.settings = settings;
        this.conversationDao = database.conversationDao();
        this.senderDao = database.senderDao();
        this.messageDao = database.messageDao();
        this.mediaDao = database.mediaDao();
        this.recallDao = database.recallDao();
        this.eventDao = database.eventDao();
    }

    /**
     * 单条消息入库：会话/发送者 upsert + 消息唯一约束去重 + 媒体关联，整体在一个事务内。
     */
    public long insert(MsgEnvelope envelope) {
        if (envelope == null) {
            return -1L;
        }
        ensureSearchIndex();
        return database.runInTransaction(() -> insertEnvelopeInternal(envelope));
    }

    /**
     * 批量入库（方案 §7）：单事务写入，≤50 条/批由 BatchWriter 控制。
     */
    public int insertBatch(List<MsgEnvelope> envelopes) {
        if (envelopes == null || envelopes.isEmpty()) {
            return 0;
        }
        ensureSearchIndex();
        return database.runInTransaction(() -> {
            int inserted = 0;
            for (MsgEnvelope envelope : envelopes) {
                if (envelope != null && insertEnvelopeInternal(envelope) > 0) {
                    inserted++;
                }
            }
            return inserted;
        });
    }

    private long insertEnvelopeInternal(MsgEnvelope envelope) {
        long now = System.currentTimeMillis();
        ConversationEntity conversation = conversationDao.findByKey(envelope.getConversationKey());
        if (conversation == null) {
            ConversationEntity created = new ConversationEntity();
            created.convKey = envelope.getConversationKey();
            created.packageName = envelope.getPackageName();
            created.title = envelope.getConversationTitle();
            created.type = envelope.getConversationType().name();
            created.createdAt = now;
            created.lastMessageAt = envelope.getTimestamp();
            created.blacklisted = settings.isConversationIgnored(envelope.getConversationKey());
            long id = conversationDao.insert(created);
            if (id == -1L) {
                conversation = conversationDao.findByKey(envelope.getConversationKey());
            } else {
                created.id = id;
                conversation = created;
            }
        }
        if (conversation == null) {
            return -1L;
        }
        conversationDao.touch(conversation.id, envelope.getConversationTitle(), envelope.getTimestamp());

        SenderEntity sender = senderDao.findByKey(envelope.getSender().getKey());
        if (sender == null) {
            SenderEntity created = new SenderEntity();
            created.senderKey = envelope.getSender().getKey();
            created.packageName = envelope.getPackageName();
            created.name = envelope.getSender().getName();
            created.firstSeenAt = now;
            created.lastSeenAt = now;
            long id = senderDao.insert(created);
            if (id == -1L) {
                sender = senderDao.findByKey(envelope.getSender().getKey());
            } else {
                created.id = id;
                sender = created;
            }
        } else {
            senderDao.touch(sender.id, envelope.getSender().getName(), now);
        }
        if (sender == null) {
            return -1L;
        }

        if (isNearDuplicate(conversation.id, sender.id, envelope)) {
            return -1L;
        }

        MessageEntity message = new MessageEntity();
        message.dedupKey = envelope.getDedupKey();
        message.conversationId = conversation.id;
        message.senderId = sender.id;
        message.kind = envelope.getKind().name();
        message.text = envelope.getText();
        message.timestamp = envelope.getTimestamp();
        message.timestampPost = envelope.getPostTime();
        message.timestampRecv = envelope.getReceivedAt();
        message.timestampMessage = envelope.getMessageTimestamp();
        message.capturedAt = envelope.getCapturedAt();
        message.source = envelope.getSource().name();
        message.confidence = envelope.getConfidence();
        message.parserVersion = envelope.getParserVersion();
        message.appVersion = envelope.getAppVersion();
        message.notificationKey = envelope.getNotificationKey();
        message.hidden = envelope.isContentHidden();
        String names = envelope.getConversationTitle() + " " + envelope.getSender().getName();
        message.pinyinFull = Pinyin.full(names);
        message.pinyinInitials = Pinyin.initials(names);

        long messageId = messageDao.insert(message);
        if (messageId == -1L) {
            return -1L;
        }
        if (ftsAvailable) {
            indexFts(envelope, conversation.title, sender.name);
        }
        insertMedia(messageId, envelope);
        return messageId;
    }

    /**
     * 近似重复判定（方案 §6）：同 conv/sender、10 秒时间桶内编辑距离 ≤ 2。
     * 仅对长文本生效，避免短消息被误杀（见待确认清单）。
     */
    private boolean isNearDuplicate(long conversationId, long senderId, MsgEnvelope envelope) {
        String text = TextNormalizer.normalize(envelope.getText());
        if (text.length() < TextNormalizer.NEAR_DUPLICATE_MIN_LENGTH) {
            return false;
        }
        long timestamp = envelope.getTimestamp();
        List<String> recent = messageDao.recentTexts(conversationId, senderId,
                timestamp - NEAR_DUPLICATE_WINDOW_MS, timestamp + NEAR_DUPLICATE_WINDOW_MS);
        for (String existing : recent) {
            if (TextNormalizer.isNearDuplicate(existing, envelope.getText())) {
                return true;
            }
        }
        return false;
    }

    private void insertMedia(long messageId, MsgEnvelope envelope) {
        if (!settings.isMediaCaptureEnabled()) {
            return;
        }
        String ref = envelope.getMediaRef();
        MediaState mediaState = envelope.getMediaState();
        if (ref != null && !ref.isEmpty() && mediaStore.isManagedPath(ref)) {
            File file = new File(ref);
            if (file.isFile()) {
                if (file.length() > SettingsRepository.MAX_MEDIA_FILE_BYTES) {
                    mediaStore.deleteQuietly(ref);
                    insertMediaState(messageId, envelope, MediaState.TOO_LARGE);
                    return;
                }
                MediaEntity media = new MediaEntity();
                media.messageId = messageId;
                media.kind = envelope.getKind().name();
                media.mime = envelope.getMediaMime();
                media.size = file.length();
                media.localPath = ref;
                media.source = envelope.getSource().name();
                media.sha256 = mediaStore.sha256(file);
                media.createdAt = System.currentTimeMillis();
                media.state = MediaState.OK.name();
                mediaDao.insert(media);
                return;
            }
        }
        if (mediaState == MediaState.MISSING || mediaState == MediaState.TOO_LARGE) {
            insertMediaState(messageId, envelope, mediaState);
        }
    }

    private void insertMediaState(long messageId, MsgEnvelope envelope, MediaState state) {
        MediaEntity media = new MediaEntity();
        media.messageId = messageId;
        media.kind = envelope.getKind().name();
        media.mime = envelope.getMediaMime();
        media.size = 0;
        media.localPath = "";
        media.source = envelope.getSource().name();
        media.sha256 = null;
        media.createdAt = System.currentTimeMillis();
        media.state = state.name();
        mediaDao.insert(media);
    }

    public void applyRecall(RecallCandidate candidate) {
        if (candidate == null) {
            return;
        }
        Long messageId = messageDao.findIdByDedupKey(candidate.getMessageDedupKey());
        if (messageId == null) {
            recordEvent("RECALL_TARGET_MISSING", candidate.getPackageName(),
                    candidate.getConversationKey(), candidate.getConversationTitle(),
                    "dedup_missing", candidate.getRecalledAt());
            return;
        }
        String inferredBy = candidate.getReason() == RecallReason.ACCESSIBILITY_TEXT
                || candidate.getReason() == RecallReason.SYNC_TEXT
                ? "ACCESSIBILITY" : "NOTIFICATION";
        String signals = candidate.getSignalsCsv();
        if (recallDao.countForMessage(messageId) > 0) {
            // 低置信度先落库时，后续更强信号可以升级状态与原因。
            recallDao.upgradeIfStronger(messageId, candidate.getStatus().name(),
                    candidate.getConfidence(), candidate.getReason().name(),
                    inferredBy, signals, candidate.getRecalledAt());
            return;
        }
        RecallEntity recall = new RecallEntity();
        recall.messageId = messageId;
        recall.recalledAt = candidate.getRecalledAt();
        recall.confidence = candidate.getConfidence();
        recall.status = candidate.getStatus().name();
        recall.reason = candidate.getReason().name();
        recall.inferredBy = inferredBy;
        recall.signals = signals;
        recall.createdAt = System.currentTimeMillis();
        recallDao.insert(recall);
    }

    /**
     * 用户标记误报：更新撤回状态并驱动自适应阈值上调（方案 §6/§12）。
     */
    public boolean markRecallFalsePositive(String dedupKey) {
        if (dedupKey == null || dedupKey.isEmpty()) {
            return false;
        }
        Long messageId = messageDao.findIdByDedupKey(dedupKey);
        if (messageId == null) {
            return false;
        }
        int updated = recallDao.updateStatusByMessageId(messageId, "FALSE_POSITIVE");
        if (updated > 0) {
            settings.recordRecallFalsePositive();
            return true;
        }
        return false;
    }

    public boolean markRecallFalsePositiveByMessageId(long messageId) {
        int updated = recallDao.updateStatusByMessageId(messageId, "FALSE_POSITIVE");
        if (updated > 0) {
            settings.recordRecallFalsePositive();
            return true;
        }
        return false;
    }

    public String recallStatusForDedupKey(String dedupKey) {
        return recallDao.statusByDedupKey(dedupKey);
    }

    public String recallSignalsForDedupKey(String dedupKey) {
        return recallDao.signalsByDedupKey(dedupKey);
    }

    public float recallConfidenceForDedupKey(String dedupKey) {
        Float value = recallDao.confidenceByDedupKey(dedupKey);
        return value == null ? 0f : value;
    }

    public void recordEvent(NormalizationEvent event) {
        if (event == null) {
            return;
        }
        recordEvent(event.getType().name(), event.getPackageName(), event.getConversationKey(),
                event.getConversationTitle(), event.getDetail(), event.getTimestamp(),
                event.getAppVersion());
    }

    public void recordEvent(String type, String packageName, String conversationKey,
                            String conversationTitle, String detail, long eventTime) {
        recordEvent(type, packageName, conversationKey, conversationTitle, detail, eventTime, null);
    }

    public void recordEvent(String type, String packageName, String conversationKey,
                            String conversationTitle, String detail, long eventTime,
                            String appVersion) {
        try {
            long now = System.currentTimeMillis();
            String safeKey = conversationKey == null ? "" : conversationKey;
            if (eventDao.countRecent(type, safeKey, now - EVENT_DEDUP_WINDOW_MS) > 0) {
                return;
            }
            EventEntity event = new EventEntity();
            event.type = type;
            event.packageName = packageName;
            event.conversationKey = conversationKey;
            event.conversationTitle = conversationTitle;
            event.detail = detail == null ? "" : (detail.length() > 160 ? detail.substring(0, 160) : detail);
            event.appVersion = appVersion;
            event.createdAt = now;
            eventDao.insert(event);
        } catch (Exception e) {
            // 事件日志是诊断辅助，写失败不能反过来中断捕获管线。
            Log.w(TAG, "event write failed: " + e.getClass().getSimpleName());
        }
    }

    /**
     * 服务重连后回填引擎，用于无障碍撤回匹配。
     */
    public List<MsgEnvelope> loadRecentEnvelopes(int limit) {
        List<RecentMessageRow> rows = messageDao.recentMessages(limit);
        List<MsgEnvelope> messages = new ArrayList<>(rows.size());
        for (RecentMessageRow row : rows) {
            ConversationType conversationType = safeConversationType(row.convType);
            MessageKind kind = safeMessageKind(row.kind);
            CaptureSource source = safeSource(row.source);
            SenderRef sender = SenderRef.of(row.senderKey, row.senderName, null, false);
            messages.add(MsgEnvelope.builder()
                    .packageName(row.packageName)
                    .notificationKey(row.notificationKey)
                    .conversationKey(row.convKey)
                    .conversationTitle(row.convTitle)
                    .conversationType(conversationType)
                    .sender(sender)
                    .kind(kind)
                    .text(row.text)
                    .timestamp(row.timestamp)
                    .capturedAt(row.capturedAt)
                    .dedupKey(row.dedupKey)
                    .source(source)
                    .confidence(row.confidence)
                    .parserVersion(row.parserVersion)
                    .appVersion(row.appVersion)
                    .build());
        }
        return messages;
    }

    /**
     * 按保留期清理。删除消息会级联删除召回与媒体行，文件需要单独删除。
     */
    public int prune(int retentionDays) {
        if (retentionDays <= 0) {
            return 0;
        }
        long cutoff = System.currentTimeMillis() - retentionDays * DAY_MS;
        List<String> paths = mediaDao.pathsForMessagesBefore(cutoff);
        int deleted = messageDao.deleteBefore(cutoff);
        conversationDao.deleteEmpty();
        senderDao.deleteOrphans();
        for (String path : paths) {
            mediaStore.deleteQuietly(path);
        }
        eventDao.deleteBefore(System.currentTimeMillis() - 180 * DAY_MS);
        Log.i(TAG, "prune: messages=" + deleted);
        return deleted;
    }

    /**
     * Recall-Only 场景（方案 §13）：24h 滚动删除未撤回的普通消息，撤回消息保留。
     */
    public int pruneNonRecalledBefore(long cutoff) {
        List<String> paths = mediaDao.pathsForNonRecalledBefore(cutoff);
        int deleted = messageDao.deleteNonRecalledBefore(cutoff);
        conversationDao.deleteEmpty();
        senderDao.deleteOrphans();
        for (String path : paths) {
            mediaStore.deleteQuietly(path);
        }
        if (deleted > 0) {
            Log.i(TAG, "pruneNonRecalled: messages=" + deleted);
        }
        return deleted;
    }

    public void clearAll() {
        List<String> paths = mediaDao.allPaths();
        database.runInTransaction(() -> {
            messageDao.deleteAll();
            recallDao.deleteAll();
            mediaDao.deleteAll();
            conversationDao.deleteAll();
            senderDao.deleteAll();
            eventDao.deleteAll();
        });
        if (ftsAvailable) {
            try {
                MessageFts.clear(database.getOpenHelper().getWritableDatabase());
            } catch (RuntimeException e) {
                Log.w(TAG, "fts clear failed: " + e.getClass().getSimpleName());
            }
        }
        for (String path : paths) {
            mediaStore.deleteQuietly(path);
        }
        mediaStore.clearAll();
    }

    public LiveData<List<ConversationRow>> observeConversations() {
        return conversationDao.observeAll();
    }

    public LiveData<List<MessageRow>> observeMessages(long conversationId) {
        return messageDao.observeByConversation(conversationId);
    }

    public LiveData<List<RecallRow>> observeRecalls() {
        return recallDao.observeAll();
    }

    public LiveData<List<MediaRow>> observeGallery() {
        return mediaDao.observeGallery();
    }

    public List<MediaRow> mediaGalleryRows() {
        return mediaDao.galleryRows();
    }

    public List<SearchRow> search(String query, String filter, int limit) {
        String safeQuery = query == null ? "" : query.trim();
        String safeFilter = filter == null || filter.isEmpty() ? "all" : filter;
        int safeLimit = Math.max(1, Math.min(limit, 500));
        if (!safeQuery.isEmpty()) {
            String match = SearchTokenizer.matchQuery(safeQuery);
            if (!match.isEmpty()) {
                ensureSearchIndex();
                if (ftsAvailable) {
                    try {
                        List<SearchRow> rows = searchByFts(match, safeFilter, safeLimit);
                        if (!rows.isEmpty()) {
                            return rows;
                        }
                    } catch (RuntimeException e) {
                        Log.w(TAG, "fts search failed, fallback LIKE: "
                                + e.getClass().getSimpleName());
                    }
                }
            }
        }
        return messageDao.search(safeQuery, safeFilter, safeLimit);
    }

    private List<SearchRow> searchByFts(String match, String filter, int limit) {
        StringBuilder sql = new StringBuilder();
        sql.append("SELECT m.id AS id, m.text AS text, m.kind AS kind, m.timestamp AS timestamp, ")
                .append("c.id AS conversationId, c.title AS conversationTitle, s.name AS senderName, ")
                .append("r.id AS recallId ")
                .append("FROM messages m ")
                .append("INNER JOIN message_fts f ON f.dedupKey = m.dedupKey ")
                .append("INNER JOIN conversations c ON m.conversationId = c.id ")
                .append("LEFT JOIN senders s ON m.senderId = s.id ")
                .append("LEFT JOIN recalls r ON r.messageId = m.id ")
                .append("WHERE message_fts MATCH ? AND (");
        if ("media".equals(filter)) {
            sql.append("m.kind IN ('IMAGE','VIDEO','VOICE','FILE')");
        } else if ("recall".equals(filter)) {
            sql.append("r.id IS NOT NULL");
        } else {
            sql.append("1 = 1");
        }
        sql.append(") ORDER BY m.timestamp DESC LIMIT ").append(limit);
        return messageDao.searchRaw(new SimpleSQLiteQuery(sql.toString(), new Object[]{match}));
    }

    /**
     * 建立/校验 FTS 影子表，并在升级后为历史消息补建索引（方案 §6）。
     */
    public void ensureSearchIndex() {
        synchronized (ftsLock) {
            if (ftsChecked) {
                return;
            }
            try {
                SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
                ftsAvailable = MessageFts.create(db);
                if (ftsAvailable) {
                    long messages = scalarLong(db, "SELECT COUNT(*) FROM messages");
                    long indexed = scalarLong(db, "SELECT COUNT(*) FROM message_fts");
                    if (indexed < messages) {
                        MessageFts.clear(db);
                        rebuildIndex(db);
                    }
                }
            } catch (RuntimeException e) {
                ftsAvailable = false;
                Log.w(TAG, "fts init failed, fallback LIKE: " + e.getClass().getSimpleName());
            } finally {
                ftsChecked = true;
            }
        }
    }

    private void rebuildIndex(SupportSQLiteDatabase db) {
        try (Cursor cursor = db.query("SELECT m.dedupKey, m.text, c.title, s.name "
                + "FROM messages m INNER JOIN conversations c ON m.conversationId = c.id "
                + "LEFT JOIN senders s ON m.senderId = s.id")) {
            while (cursor.moveToNext()) {
                String dedupKey = cursor.getString(0);
                String text = cursor.getString(1);
                String title = cursor.isNull(2) ? "" : cursor.getString(2);
                String sender = cursor.isNull(3) ? "" : cursor.getString(3);
                MessageFts.index(db, dedupKey, buildFtsContent(text, title, sender));
            }
        } catch (RuntimeException e) {
            Log.w(TAG, "fts rebuild failed: " + e.getClass().getSimpleName());
        }
    }

    private void indexFts(MsgEnvelope envelope, String conversationTitle, String senderName) {
        try {
            SupportSQLiteDatabase db = database.getOpenHelper().getWritableDatabase();
            MessageFts.index(db, envelope.getDedupKey(),
                    buildFtsContent(envelope.getText(), conversationTitle, senderName));
        } catch (RuntimeException e) {
            Log.w(TAG, "fts index failed: " + e.getClass().getSimpleName());
        }
    }

    private static String buildFtsContent(String text, String conversationTitle, String senderName) {
        StringBuilder builder = new StringBuilder();
        builder.append(SearchTokenizer.segment(text)).append(' ')
                .append(SearchTokenizer.segment(conversationTitle)).append(' ')
                .append(SearchTokenizer.segment(senderName)).append(' ')
                .append(Pinyin.full(conversationTitle)).append(' ')
                .append(Pinyin.initials(conversationTitle)).append(' ')
                .append(Pinyin.full(senderName)).append(' ')
                .append(Pinyin.initials(senderName));
        return builder.toString().trim();
    }

    private static long scalarLong(SupportSQLiteDatabase db, String sql) {
        try (Cursor cursor = db.query(sql)) {
            return cursor.moveToFirst() ? cursor.getLong(0) : 0L;
        }
    }

    public List<ArchiveMessageRow> archiveRows() {
        return messageDao.archiveRows(100_000);
    }

    public Long findMessageIdByDedupKey(String dedupKey) {
        return messageDao.findIdByDedupKey(dedupKey);
    }

    public List<ConversationEntity> allConversations() {
        return conversationDao.all();
    }

    public List<SenderEntity> allSenders() {
        return senderDao.all();
    }

    public List<MediaEntity> allMedia() {
        return mediaDao.all();
    }

    public List<EventEntity> recentEvents(int limit) {
        return eventDao.recent(Math.max(1, Math.min(limit, 500)));
    }

    public void clearEvents() {
        eventDao.deleteAll();
    }

    public int countConversations() {
        return conversationDao.count();
    }

    public int countMedia() {
        return mediaDao.count();
    }

    public long totalMediaBytes() {
        return mediaDao.totalBytes();
    }

    public boolean isMediaPathReferenced(String path) {
        return path != null && mediaDao.countByPath(path) > 0;
    }

    public List<CountRow> countByPackage() {
        return messageDao.countByPackage();
    }

    public List<CountRow> countRecallsByStatus() {
        return recallDao.countByStatus();
    }

    public List<CountRow> countEventsByType() {
        return eventDao.countByType();
    }

    /**
     * 照片选择器/媒体关联：替换消息已有媒体，旧文件在校验路径后删除。
     */
    public boolean attachMedia(long messageId, MediaStoreHelper.SavedMedia media,
                               String kind, String source) {
        if (media == null) {
            return false;
        }
        final String[] previousPath = new String[1];
        Long result = database.runInTransaction(() -> {
            MediaEntity existing = mediaDao.findByMessage(messageId);
            if (existing != null) {
                previousPath[0] = existing.localPath;
                mediaDao.deleteById(existing.id);
            }
            MediaEntity entity = new MediaEntity();
            entity.messageId = messageId;
            entity.kind = kind == null ? "UNKNOWN" : kind;
            entity.mime = media.getMime();
            entity.size = media.getSize();
            entity.localPath = media.getPath();
            entity.source = source == null ? "IMPORT" : source;
            entity.sha256 = media.getSha256();
            entity.createdAt = System.currentTimeMillis();
            entity.state = MediaState.OK.name();
            return mediaDao.insert(entity);
        });
        if (previousPath[0] != null && !previousPath[0].equals(media.getPath())) {
            mediaStore.deleteQuietly(previousPath[0]);
        }
        return result != null && result != -1L;
    }

    /**
     * 媒体配额清理：从最旧媒体开始删，直到低于上限；消息保留，只是失去媒体附件。
     */
    public int pruneMediaToBytes(long maxBytes) {
        if (maxBytes <= 0) {
            return 0;
        }
        long total = mediaDao.totalBytes();
        int deleted = 0;
        while (total > maxBytes) {
            List<MediaEntity> oldest = mediaDao.oldest(50);
            if (oldest.isEmpty()) {
                break;
            }
            for (MediaEntity entity : oldest) {
                mediaDao.deleteById(entity.id);
                mediaStore.deleteQuietly(entity.localPath);
                total -= Math.max(0, entity.size);
                deleted++;
            }
        }
        if (deleted > 0) {
            Log.i(TAG, "pruneMedia: deleted=" + deleted + " remainingBytes=" + total);
        }
        return deleted;
    }

    public LiveData<Integer> observeMessageCount() {
        return messageDao.observeCount();
    }

    public int countMessages() {
        return messageDao.count();
    }

    public int countRecalls() {
        return recallDao.count();
    }

    public LiveData<Integer> observeRecallCount() {
        return recallDao.observeCount();
    }

    public LiveData<Long> observeMediaBytes() {
        return mediaDao.observeTotalBytes();
    }

    public ConversationEntity findConversation(long id) {
        return conversationDao.findById(id);
    }

    public boolean setConversationBlacklisted(String conversationKey, boolean blacklisted) {
        if (conversationKey == null || conversationKey.isEmpty()) {
            return false;
        }
        return conversationDao.setBlacklisted(conversationKey, blacklisted) > 0;
    }

    public String getDatabasePath() {
        return context.getDatabasePath("anti-recall.db").getAbsolutePath();
    }

    private static ConversationType safeConversationType(String value) {
        try {
            return ConversationType.valueOf(value);
        } catch (Exception e) {
            return ConversationType.UNKNOWN;
        }
    }

    private static MessageKind safeMessageKind(String value) {
        try {
            return MessageKind.valueOf(value);
        } catch (Exception e) {
            return MessageKind.UNKNOWN;
        }
    }

    private static CaptureSource safeSource(String value) {
        try {
            return CaptureSource.valueOf(value);
        } catch (Exception e) {
            return CaptureSource.NOTIFICATION;
        }
    }
}
