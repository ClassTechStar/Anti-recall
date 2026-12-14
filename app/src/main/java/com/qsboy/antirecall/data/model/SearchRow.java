/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

public class SearchRow {

    @ColumnInfo(name = "id")
    public long id;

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
    @ColumnInfo(name = "recallId")
    public Long recallId;
}
