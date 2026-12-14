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

@Entity(tableName = "senders",
        indices = {@Index(value = {"senderKey"}, unique = true)})
public class SenderEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String senderKey = "";

    @NonNull
    public String packageName = "";

    @NonNull
    public String name = "";

    @Nullable
    public String avatarPath;

    @Nullable
    public String remark;

    public long firstSeenAt;

    public long lastSeenAt;
}
