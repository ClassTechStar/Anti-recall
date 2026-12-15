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

import com.qsboy.antirecall.data.entity.RecallEntity;
import com.qsboy.antirecall.data.model.CountRow;
import com.qsboy.antirecall.data.model.RecallRow;

import java.util.List;

@Dao
public interface RecallDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(RecallEntity entity);

    @Query("SELECT COUNT(*) FROM recalls WHERE messageId = :messageId")
    int countForMessage(long messageId);

    @Query("SELECT r.status FROM recalls r INNER JOIN messages m ON r.messageId = m.id "
            + "WHERE m.dedupKey = :dedupKey LIMIT 1")
    String statusByDedupKey(String dedupKey);

    @Query("SELECT r.signals FROM recalls r INNER JOIN messages m ON r.messageId = m.id "
            + "WHERE m.dedupKey = :dedupKey LIMIT 1")
    String signalsByDedupKey(String dedupKey);

    @Query("SELECT r.confidence FROM recalls r INNER JOIN messages m ON r.messageId = m.id "
            + "WHERE m.dedupKey = :dedupKey LIMIT 1")
    Float confidenceByDedupKey(String dedupKey);

    @Query("UPDATE recalls SET status = :status, confidence = :confidence, reason = :reason, "
            + "inferredBy = :inferredBy, signals = :signals, recalledAt = :recalledAt "
            + "WHERE messageId = :messageId AND confidence < :confidence")
    int upgradeIfStronger(long messageId, String status, float confidence, String reason,
                          String inferredBy, String signals, long recalledAt);

    @Query("UPDATE recalls SET status = :status WHERE messageId = :messageId")
    int updateStatusByMessageId(long messageId, String status);

    @Query("SELECT r.id AS id, r.messageId AS messageId, r.recalledAt AS recalledAt, "
            + "r.confidence AS confidence, r.status AS status, r.reason AS reason, "
            + "r.signals AS signals, "
            + "m.text AS text, m.kind AS kind, m.timestamp AS timestamp, "
            + "c.id AS conversationId, c.title AS conversationTitle, s.name AS senderName "
            + "FROM recalls r "
            + "INNER JOIN messages m ON r.messageId = m.id "
            + "INNER JOIN conversations c ON m.conversationId = c.id "
            + "LEFT JOIN senders s ON m.senderId = s.id "
            + "ORDER BY r.recalledAt DESC")
    LiveData<List<RecallRow>> observeAll();

    @Query("SELECT COUNT(*) FROM recalls")
    LiveData<Integer> observeCount();

    @Query("SELECT COUNT(*) FROM recalls")
    int count();

    @Query("SELECT * FROM recalls ORDER BY recalledAt ASC")
    List<RecallEntity> all();

    @Query("SELECT status AS name, COUNT(*) AS count FROM recalls GROUP BY status")
    List<CountRow> countByStatus();

    @Query("DELETE FROM recalls")
    void deleteAll();
}
