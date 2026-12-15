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

import com.qsboy.antirecall.data.entity.RuleSetEntity;

import java.util.List;

@Dao
public interface RuleSetDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    void upsert(RuleSetEntity entity);

    @Query("SELECT * FROM ruleset WHERE active = 1 ORDER BY appliedAt DESC LIMIT 1")
    RuleSetEntity active();

    @Query("SELECT * FROM ruleset WHERE ver = :ver LIMIT 1")
    RuleSetEntity findByVer(String ver);

    @Query("SELECT * FROM ruleset ORDER BY appliedAt DESC")
    List<RuleSetEntity> all();

    @Query("SELECT * FROM ruleset WHERE ver != :excludeVer AND payload != '' ORDER BY appliedAt DESC LIMIT 1")
    RuleSetEntity latestRemoteExcluding(String excludeVer);

    @Query("SELECT * FROM ruleset WHERE source = 'REMOTE' ORDER BY appliedAt DESC LIMIT 1")
    RuleSetEntity latestRemote();

    @Query("UPDATE ruleset SET active = 0")
    void deactivateAll();

    @Query("UPDATE ruleset SET active = 1 WHERE ver = :ver")
    int activate(String ver);

    @Query("DELETE FROM ruleset WHERE ver = :ver")
    void deleteByVer(String ver);

    @Query("DELETE FROM ruleset")
    void deleteAll();
}
