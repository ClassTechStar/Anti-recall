/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.dao;

import androidx.lifecycle.LiveData;
import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.qsboy.antirecall.data.entity.EventEntity;
import com.qsboy.antirecall.data.model.CountRow;

import java.util.List;

@Dao
public interface EventDao {

    @Insert
    long insert(EventEntity entity);

    @Query("SELECT COUNT(*) FROM events WHERE type = :type "
            + "AND IFNULL(conversationKey, '') = :conversationKey AND createdAt >= :since")
    int countRecent(String type, String conversationKey, long since);

    @Query("SELECT * FROM events ORDER BY createdAt DESC LIMIT :limit")
    LiveData<List<EventEntity>> observeRecent(int limit);

    @Query("SELECT * FROM events ORDER BY createdAt DESC LIMIT :limit")
    List<EventEntity> recent(int limit);

    @Query("SELECT type AS name, COUNT(*) AS count FROM events GROUP BY type ORDER BY count DESC")
    List<CountRow> countByType();

    @Query("DELETE FROM events WHERE createdAt < :cutoff")
    int deleteBefore(long cutoff);

    @Query("DELETE FROM events")
    void deleteAll();
}
