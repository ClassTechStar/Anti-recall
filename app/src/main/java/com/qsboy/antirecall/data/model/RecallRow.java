/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

public class RecallRow {

    @ColumnInfo(name = "id")
    public long id;

    @ColumnInfo(name = "messageId")
    public long messageId;

    @ColumnInfo(name = "recalledAt")
    public long recalledAt;

    @ColumnInfo(name = "confidence")
    public float confidence;

    @ColumnInfo(name = "status")
    public String status;

    @ColumnInfo(name = "reason")
    public String reason;

    @ColumnInfo(name = "text")
    public String text;

    @ColumnInfo(name = "kind")
    public String kind;

    @ColumnInfo(name = "timestamp")
    public long timestamp;

    @ColumnInfo(name = "conversationId")
    public long conversationId;

    @ColumnInfo(name = "conversationTitle")
    public String conversationTitle;

    @Nullable
    @ColumnInfo(name = "senderName")
    public String senderName;

    @Nullable
    @ColumnInfo(name = "signals")
    public String signals;
}
