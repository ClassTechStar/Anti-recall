/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "conversations",
        indices = {
                @Index(value = {"convKey"}, unique = true),
                @Index("lastMessageAt")
        })
public class ConversationEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String convKey = "";

    @NonNull
    public String packageName = "";

    @NonNull
    public String title = "";

    @NonNull
    public String type = "UNKNOWN";

    public boolean pinned;

    @ColumnInfo(defaultValue = "0")
    public boolean blacklisted;

    @Nullable
    public String remark;

    public long createdAt;

    public long lastMessageAt;
}
