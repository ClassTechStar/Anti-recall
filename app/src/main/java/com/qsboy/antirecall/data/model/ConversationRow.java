/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

public class ConversationRow {

    @ColumnInfo(name = "id")
    public long id;

    @ColumnInfo(name = "title")
    public String title;

    @ColumnInfo(name = "packageName")
    public String packageName;

    @ColumnInfo(name = "type")
    public String type;

    @ColumnInfo(name = "lastMessageAt")
    public long lastMessageAt;

    @ColumnInfo(name = "pinned")
    public boolean pinned;

    @Nullable
    @ColumnInfo(name = "lastText")
    public String lastText;

    @Nullable
    @ColumnInfo(name = "lastKind")
    public String lastKind;

    @ColumnInfo(name = "recallCount")
    public int recallCount;
}
