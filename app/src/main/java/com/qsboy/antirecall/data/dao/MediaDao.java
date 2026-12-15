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

import com.qsboy.antirecall.data.entity.MediaEntity;
import com.qsboy.antirecall.data.model.MediaRow;

import java.util.List;

@Dao
public interface MediaDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    long insert(MediaEntity entity);

    @Query("SELECT * FROM media WHERE messageId = :messageId LIMIT 1")
    MediaEntity findByMessage(long messageId);

    @Query("SELECT md.id AS id, md.messageId AS messageId, md.localPath AS localPath, "
            + "md.mime AS mime, md.kind AS kind, md.size AS size, md.createdAt AS createdAt, "
            + "md.state AS state, "
            + "m.timestamp AS messageTime, c.id AS conversationId, c.title AS conversationTitle, "
            + "s.name AS senderName "
            + "FROM media md "
            + "INNER JOIN messages m ON md.messageId = m.id "
            + "INNER JOIN conversations c ON m.conversationId = c.id "
            + "LEFT JOIN senders s ON m.senderId = s.id "
            + "WHERE md.state = 'OK' AND md.localPath != '' "
            + "ORDER BY m.timestamp DESC")
    LiveData<List<MediaRow>> observeGallery();

    @Query("SELECT md.id AS id, md.messageId AS messageId, md.localPath AS localPath, "
            + "md.mime AS mime, md.kind AS kind, md.size AS size, md.createdAt AS createdAt, "
            + "md.state AS state, "
            + "m.timestamp AS messageTime, c.id AS conversationId, c.title AS conversationTitle, "
            + "s.name AS senderName "
            + "FROM media md "
            + "INNER JOIN messages m ON md.messageId = m.id "
            + "INNER JOIN conversations c ON m.conversationId = c.id "
            + "LEFT JOIN senders s ON m.senderId = s.id "
            + "WHERE md.state = 'OK' AND md.localPath != '' "
            + "ORDER BY m.timestamp DESC")
    List<MediaRow> galleryRows();

    @Query("SELECT localPath FROM media WHERE state = 'OK' AND localPath != '' AND messageId IN "
            + "(SELECT id FROM messages WHERE timestamp < :cutoff)")
    List<String> pathsForMessagesBefore(long cutoff);

    @Query("SELECT localPath FROM media WHERE state = 'OK' AND localPath != '' AND messageId IN "
            + "(SELECT id FROM messages WHERE timestamp < :cutoff "
            + "AND id NOT IN (SELECT messageId FROM recalls))")
    List<String> pathsForNonRecalledBefore(long cutoff);

    @Query("SELECT localPath FROM media WHERE localPath != ''")
    List<String> allPaths();

    @Query("SELECT * FROM media ORDER BY createdAt ASC")
    List<MediaEntity> all();

    @Query("SELECT * FROM media ORDER BY createdAt ASC LIMIT :limit")
    List<MediaEntity> oldest(int limit);

    @Query("SELECT IFNULL(SUM(size), 0) FROM media")
    LiveData<Long> observeTotalBytes();

    @Query("SELECT IFNULL(SUM(size), 0) FROM media")
    long totalBytes();

    @Query("SELECT COUNT(*) FROM media WHERE state = 'OK'")
    int count();

    @Query("SELECT COUNT(*) FROM media WHERE localPath = :path AND localPath != ''")
    int countByPath(String path);

    @Query("DELETE FROM media WHERE id = :id")
    void deleteById(long id);

    @Query("DELETE FROM media")
    void deleteAll();
}
