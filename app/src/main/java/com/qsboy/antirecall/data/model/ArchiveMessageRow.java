/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data.model;

import androidx.annotation.Nullable;
import androidx.room.ColumnInfo;

/**
 * 导出/备份使用的扁平消息行。
 */
public class ArchiveMessageRow {

    @ColumnInfo(name = "id")
    public long id;

    @ColumnInfo(name = "conversationId")
    public long conversationId;

    @ColumnInfo(name = "conversationTitle")
    public String conversationTitle;

    @ColumnInfo(name = "packageName")
    public String packageName;

    @ColumnInfo(name = "conversationType")
    public String conversationType;

    @ColumnInfo(name = "convKey")
    public String convKey;

    @Nullable
    @ColumnInfo(name = "senderName")
    public String senderName;

    @Nullable
    @ColumnInfo(name = "senderKey")
    public String senderKey;

    @ColumnInfo(name = "kind")
    public String kind;

    @ColumnInfo(name = "text")
    public String text;

    @ColumnInfo(name = "timestamp")
    public long timestamp;

    @ColumnInfo(name = "capturedAt")
    public long capturedAt;

    @ColumnInfo(name = "dedupKey")
    public String dedupKey;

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

    @Nullable
    @ColumnInfo(name = "notificationKey")
    public String notificationKey;

    @Nullable
    @ColumnInfo(name = "recallStatus")
    public String recallStatus;

    @Nullable
    @ColumnInfo(name = "recallReason")
    public String recallReason;

    @Nullable
    @ColumnInfo(name = "recallInferredBy")
    public String recallInferredBy;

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
}
