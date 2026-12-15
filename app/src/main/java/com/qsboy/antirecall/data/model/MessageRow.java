/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

public class MessageRow {

    @ColumnInfo(name = "id")
    public long id;

    @ColumnInfo(name = "text")
    public String text;

    @ColumnInfo(name = "kind")
    public String kind;

    @ColumnInfo(name = "timestamp")
    public long timestamp;

    @ColumnInfo(name = "capturedAt")
    public long capturedAt;

    @ColumnInfo(name = "hidden")
    public boolean hidden;

    @Nullable
    @ColumnInfo(name = "senderName")
    public String senderName;

    @Nullable
    @ColumnInfo(name = "senderKey")
    public String senderKey;

    @Nullable
    @ColumnInfo(name = "recallId")
    public Long recallId;

    @Nullable
    @ColumnInfo(name = "recallStatus")
    public String recallStatus;

    @Nullable
    @ColumnInfo(name = "recallConfidence")
    public Float recallConfidence;

    @Nullable
    @ColumnInfo(name = "recalledAt")
    public Long recalledAt;

    @Nullable
    @ColumnInfo(name = "mediaPath")
    public String mediaPath;

    @Nullable
    @ColumnInfo(name = "mediaMime")
    public String mediaMime;

    @Nullable
    @ColumnInfo(name = "mediaState")
    public String mediaState;

    @Nullable
    @ColumnInfo(name = "parserVersion")
    public String parserVersion;

    @Nullable
    @ColumnInfo(name = "appVersion")
    public String appVersion;

    @ColumnInfo(name = "confidence")
    public float confidence;

    @ColumnInfo(name = "timestampPost")
    public long timestampPost;

    @ColumnInfo(name = "timestampRecv")
    public long timestampRecv;

    @ColumnInfo(name = "timestampMessage")
    public long timestampMessage;

    @Nullable
    @ColumnInfo(name = "recallSignals")
    public String recallSignals;
}
