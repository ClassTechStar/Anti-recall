/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.OnConflictStrategy;
import androidx.room.Query;

import com.qsboy.antirecall.data.entity.SenderEntity;

import java.util.List;

@Dao
public interface SenderDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(SenderEntity entity);

    @Query("SELECT * FROM senders WHERE senderKey = :senderKey LIMIT 1")
    SenderEntity findByKey(String senderKey);

    @Query("SELECT * FROM senders ORDER BY firstSeenAt ASC")
    List<SenderEntity> all();

    @Query("UPDATE senders SET name = :name, lastSeenAt = :lastSeenAt WHERE id = :id")
    void touch(long id, String name, long lastSeenAt);

    @Query("DELETE FROM senders")
    void deleteAll();

    @Query("DELETE FROM senders WHERE id NOT IN (SELECT DISTINCT senderId FROM messages)")
    int deleteOrphans();
}
