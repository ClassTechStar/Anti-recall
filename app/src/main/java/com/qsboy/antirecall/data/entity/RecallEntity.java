/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.entity;

import androidx.annotation.NonNull;
import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(tableName = "recalls",
        foreignKeys = @ForeignKey(entity = MessageEntity.class,
                parentColumns = "id", childColumns = "messageId",
                onDelete = ForeignKey.CASCADE),
        indices = {
                @Index(value = {"messageId"}, unique = true),
                @Index("recalledAt")
        })
public class RecallEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    public long messageId;

    public long recalledAt;

    public float confidence;

    @NonNull
    public String status = "SUSPECTED";

    @NonNull
    public String reason = "NOTIFICATION_UPDATED";

    @NonNull
    public String inferredBy = "NOTIFICATION";

    public long createdAt;
}
