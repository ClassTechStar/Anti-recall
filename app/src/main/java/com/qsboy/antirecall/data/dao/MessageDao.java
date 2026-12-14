/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.qsboy.antirecall.data.entity.MessageEntity;
import com.qsboy.antirecall.data.model.ArchiveMessageRow;
import com.qsboy.antirecall.data.model.CountRow;
import com.qsboy.antirecall.data.model.MessageRow;
import com.qsboy.antirecall.data.model.RecentMessageRow;
import com.qsboy.antirecall.data.model.SearchRow;

import java.util.List;

@Dao
public interface MessageDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(MessageEntity entity);

    @Query("SELECT id FROM messages WHERE dedupKey = :dedupKey LIMIT 1")
    Long findIdByDedupKey(String dedupKey);

    @Query("SELECT m.id AS id, m.text AS text, m.kind AS kind, m.timestamp AS timestamp, "
            + "c.id AS conversationId, c.title AS conversationTitle, s.name AS senderName, "
            + "r.id AS recallId "
            + "FROM messages m "
            + "INNER JOIN conversations c ON m.conversationId = c.id "
            + "LEFT JOIN senders s ON m.senderId = s.id "
            + "LEFT JOIN recalls r ON r.messageId = m.id "
            + "WHERE (:query = '' OR m.text LIKE '%' || :query || '%' "
            + "OR c.title LIKE '%' || :query || '%' "
            + "OR IFNULL(s.name, '') LIKE '%' || :query || '%') "
            + "AND (:filter = 'all' "
            + "OR (:filter = 'media' AND m.kind IN ('IMAGE','VIDEO','VOICE','FILE')) "
            + "OR (:filter = 'recall' AND r.id IS NOT NULL)) "
            + "ORDER BY m.timestamp DESC LIMIT :limit")
    List<SearchRow> search(String query, String filter, int limit);

    @Query("SELECT m.id AS id, c.id AS conversationId, c.title AS conversationTitle, "
            + "c.packageName AS packageName, c.type AS conversationType, c.convKey AS convKey, "
            + "s.name AS senderName, s.senderKey AS senderKey, m.kind AS kind, m.text AS text, "
            + "m.timestamp AS timestamp, m.capturedAt AS capturedAt, m.dedupKey AS dedupKey, "
            + "m.source AS source, m.confidence AS confidence, m.parserVersion AS parserVersion, "
            + "m.appVersion AS appVersion, m.notificationKey AS notificationKey, "
            + "r.status AS recallStatus, r.reason AS recallReason, "
            + "r.inferredBy AS recallInferredBy, r.confidence AS recallConfidence, "
            + "r.recalledAt AS recalledAt, "
            + "md.localPath AS mediaPath, md.mime AS mediaMime "
            + "FROM messages m "
            + "INNER JOIN conversations c ON m.conversationId = c.id "
            + "LEFT JOIN senders s ON m.senderId = s.id "
            + "LEFT JOIN recalls r ON r.messageId = m.id "
            + "LEFT JOIN media md ON md.messageId = m.id "
            + "ORDER BY m.timestamp ASC LIMIT :limit")
    List<ArchiveMessageRow> archiveRows(int limit);

    @Query("SELECT c.packageName AS name, COUNT(*) AS count FROM messages m "
            + "INNER JOIN conversations c ON m.conversationId = c.id "
            + "GROUP BY c.packageName ORDER BY count DESC")
    List<CountRow> countByPackage();

    @Query("SELECT m.id AS id, m.text AS text, m.kind AS kind, m.timestamp AS timestamp, "
            + "m.capturedAt AS capturedAt, m.hidden AS hidden, "
            + "s.name AS senderName, s.senderKey AS senderKey, "
            + "r.id AS recallId, r.status AS recallStatus, r.confidence AS recallConfidence, "
            + "r.recalledAt AS recalledAt, md.localPath AS mediaPath, md.mime AS mediaMime "
            + "FROM messages m "
            + "LEFT JOIN senders s ON m.senderId = s.id "
            + "LEFT JOIN recalls r ON r.messageId = m.id "
            + "LEFT JOIN media md ON md.messageId = m.id "
            + "WHERE m.conversationId = :conversationId ORDER BY m.timestamp ASC, m.id ASC")
    LiveData<List<MessageRow>> observeByConversation(long conversationId);

    @Query("SELECT m.dedupKey AS dedupKey, m.notificationKey AS notificationKey, "
            + "c.packageName AS packageName, c.convKey AS convKey, c.title AS convTitle, "
            + "c.type AS convType, s.senderKey AS senderKey, s.name AS senderName, "
            + "m.kind AS kind, m.text AS text, m.timestamp AS timestamp, m.capturedAt AS capturedAt, "
            + "m.source AS source, m.confidence AS confidence, m.parserVersion AS parserVersion, "
            + "m.appVersion AS appVersion "
            + "FROM messages m "
            + "INNER JOIN conversations c ON m.conversationId = c.id "
            + "INNER JOIN senders s ON m.senderId = s.id "
            + "ORDER BY m.timestamp DESC LIMIT :limit")
    List<RecentMessageRow> recentMessages(int limit);

    @Query("DELETE FROM messages WHERE timestamp < :cutoff")
    int deleteBefore(long cutoff);

    @Query("DELETE FROM messages")
    void deleteAll();

    @Query("SELECT COUNT(*) FROM messages")
    LiveData<Integer> observeCount();

    @Query("SELECT COUNT(*) FROM messages")
    int count();
}
