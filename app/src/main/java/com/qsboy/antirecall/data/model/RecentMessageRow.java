/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

/**
 * 服务重连后回填 RecallInferenceEngine 所需的扁平行。
 */
public class RecentMessageRow {

    @ColumnInfo(name = "dedupKey")
    public String dedupKey;

    @Nullable
    @ColumnInfo(name = "notificationKey")
    public String notificationKey;

    @ColumnInfo(name = "packageName")
    public String packageName;

    @ColumnInfo(name = "convKey")
    public String convKey;

    @ColumnInfo(name = "convTitle")
    public String convTitle;

    @ColumnInfo(name = "convType")
    public String convType;

    @ColumnInfo(name = "senderKey")
    public String senderKey;

    @ColumnInfo(name = "senderName")
    public String senderName;

    @ColumnInfo(name = "kind")
    public String kind;

    @ColumnInfo(name = "text")
    public String text;

    @ColumnInfo(name = "timestamp")
    public long timestamp;

    @ColumnInfo(name = "capturedAt")
    public long capturedAt;

    @ColumnInfo(name = "source")
    public String source;

    @ColumnInfo(name = "confidence")
    public float confidence;

    @Nullable
    @ColumnInfo(name = "parserVersion")
    public String parserVersion;

    @Nullable
    @ColumnInfo(name = "appVersion")
    public String appVersion;
}
