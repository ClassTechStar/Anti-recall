/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.entity;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.room.Entity;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "events",
        indices = {
                @Index("createdAt"),
                @Index("type")
        })
public class EventEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String type = "";

    @Nullable
    public String packageName;

    @Nullable
    public String conversationKey;

    @Nullable
    public String conversationTitle;

    @NonNull
    public String detail = "";

    @Nullable
    public String appVersion;

    public long createdAt;
}
