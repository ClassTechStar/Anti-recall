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

import com.qsboy.antirecall.data.entity.ConversationEntity;
import com.qsboy.antirecall.data.model.ConversationRow;

import java.util.List;

@Dao
public interface ConversationDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(ConversationEntity entity);

    @Query("SELECT * FROM conversations WHERE convKey = :convKey LIMIT 1")
    ConversationEntity findByKey(String convKey);

    @Query("SELECT * FROM conversations WHERE id = :id LIMIT 1")
    ConversationEntity findById(long id);

    @Query("UPDATE conversations SET title = :title, lastMessageAt = MAX(lastMessageAt, :timestamp) WHERE id = :id")
    void touch(long id, String title, long timestamp);

    @Query("UPDATE conversations SET pinned = :pinned WHERE id = :id")
    void setPinned(long id, boolean pinned);

    @Query("UPDATE conversations SET remark = :remark WHERE id = :id")
    void setRemark(long id, String remark);

    @Query("UPDATE conversations SET blacklisted = :blacklisted WHERE convKey = :convKey")
    int setBlacklisted(String convKey, boolean blacklisted);

    @Query("SELECT c.id AS id, c.title AS title, c.packageName AS packageName, c.type AS type, "
            + "c.lastMessageAt AS lastMessageAt, c.pinned AS pinned, "
            + "(SELECT m.text FROM messages m WHERE m.conversationId = c.id ORDER BY m.timestamp DESC LIMIT 1) AS lastText, "
            + "(SELECT m.kind FROM messages m WHERE m.conversationId = c.id ORDER BY m.timestamp DESC LIMIT 1) AS lastKind, "
            + "(SELECT COUNT(*) FROM recalls r INNER JOIN messages m2 ON r.messageId = m2.id "
            + " WHERE m2.conversationId = c.id) AS recallCount "
            + "FROM conversations c ORDER BY c.pinned DESC, c.lastMessageAt DESC")
    LiveData<List<ConversationRow>> observeAll();

    @Query("SELECT COUNT(*) FROM conversations")
    LiveData<Integer> observeCount();

    @Query("SELECT * FROM conversations ORDER BY lastMessageAt ASC")
    List<ConversationEntity> all();

    @Query("SELECT COUNT(*) FROM conversations")
    int count();

    @Query("DELETE FROM conversations WHERE id NOT IN (SELECT DISTINCT conversationId FROM messages)")
    int deleteEmpty();

    @Query("DELETE FROM conversations")
    void deleteAll();
}
