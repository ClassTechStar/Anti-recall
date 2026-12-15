/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

public class MediaRow {

    @ColumnInfo(name = "id")
    public long id;

    @ColumnInfo(name = "messageId")
    public long messageId;

    @ColumnInfo(name = "localPath")
    public String localPath;

    @Nullable
    @ColumnInfo(name = "mime")
    public String mime;

    @ColumnInfo(name = "kind")
    public String kind;

    @ColumnInfo(name = "size")
    public long size;

    @ColumnInfo(name = "createdAt")
    public long createdAt;

    @ColumnInfo(name = "messageTime")
    public long messageTime;

    @ColumnInfo(name = "conversationId")
    public long conversationId;

    @ColumnInfo(name = "conversationTitle")
    public String conversationTitle;

    @Nullable
    @ColumnInfo(name = "senderName")
    public String senderName;

    @Nullable
    @ColumnInfo(name = "state")
    public String state;
}
