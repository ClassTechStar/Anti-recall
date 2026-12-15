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

@Entity(tableName = "messages",
        foreignKeys = {
                @ForeignKey(entity = ConversationEntity.class,
                        parentColumns = "id", childColumns = "conversationId",
                        onDelete = ForeignKey.CASCADE),
                @ForeignKey(entity = SenderEntity.class,
                        parentColumns = "id", childColumns = "senderId",
                        onDelete = ForeignKey.CASCADE)
        },
        indices = {
                @Index(value = {"dedupKey"}, unique = true),
                @Index(value = {"conversationId", "timestamp"}),
                @Index("senderId"),
                @Index("timestamp")
        })
public class MessageEntity {

    @PrimaryKey(autoGenerate = true)
    public long id;

    @NonNull
    public String dedupKey = "";

    public long conversationId;

    public long senderId;

    @NonNull
    public String kind = "TEXT";

    @NonNull
    public String text = "";

    /** 目标 App 的原始时间（postTime / MessagingStyle.message.time），不是接收时间。 */
    public long timestamp;

    public long capturedAt;

    @NonNull
    public String source = "NOTIFICATION";

    public float confidence = 1.0f;

    @Nullable
    public String parserVersion;

    @Nullable
    public String appVersion;

    @Nullable
    public String notificationKey;

    public boolean hidden;

    /** 发送者/会话/正文的拼音全拼索引（方案 §5.2 / §6 搜索）。 */
    @NonNull
    @ColumnInfo(defaultValue = "''")
    public String pinyinFull = "";

    /** 拼音首字母索引。 */
    @NonNull
    @ColumnInfo(defaultValue = "''")
    public String pinyinInitials = "";

    /** 通知 sbn.postTime（方案 §5.3 原始时间）。 */
    @ColumnInfo(defaultValue = "0")
    public long timestampPost;

    /** 接收落库时刻。 */
    @ColumnInfo(defaultValue = "0")
    public long timestampRecv;

    /** MessagingStyle 单条消息时间。 */
    @ColumnInfo(defaultValue = "0")
    public long timestampMessage;
}
