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
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "media",
        foreignKeys = @ForeignKey(entity = MessageEntity.class,
                parentColumns = "id", childColumns = "messageId",
                onDelete = ForeignKey.CASCADE),
        indices = {
                @Index(value = {"messageId"}, unique = true),
                @Index("createdAt")
        })
public class MediaEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long messageId;

    @NonNull
    public String kind = "UNKNOWN";

    @Nullable
    public String mime;

    public long size;

    @NonNull
    public String localPath = "";

    @NonNull
    public String source = "NOTIFICATION";

    @Nullable
    public String sha256;

    public long createdAt;

    /** 媒体三态：OK / MISSING / TOO_LARGE（方案 §5.5）。 */
    @NonNull
    @ColumnInfo(defaultValue = "'OK'")
    public String state = "OK";
}
