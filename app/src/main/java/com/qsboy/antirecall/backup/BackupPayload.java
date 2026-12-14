/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.backup;

import java.util.ArrayList;
import java.util.List;

/**
 * 备份逻辑载荷。字段全部公开以便 Gson 序列化，避免反射混淆问题。
 */
public final class BackupPayload {

    public int version = 1;
    public String app = "Anti-recall";
    public long exportedAt;
    public List<Conversation> conversations = new ArrayList<>();
    public List<Sender> senders = new ArrayList<>();
    public List<Message> messages = new ArrayList<>();

    public static final class Conversation {
        public String convKey;
        public String packageName;
        public String title;
        public String type;
        public boolean pinned;
        public String remark;
        public long createdAt;
        public long lastMessageAt;
    }

    public static final class Sender {
        public String senderKey;
        public String packageName;
        public String name;
        public String avatarPath;
        public String remark;
        public long firstSeenAt;
        public long lastSeenAt;
    }

    public static final class Message {
        public String dedupKey;
        public String convKey;
        public String conversationTitle;
        public String packageName;
        public String conversationType;
        public String senderKey;
        public String senderName;
        public String kind;
        public String text;
        public long timestamp;
        public long capturedAt;
        public String source;
        public float confidence;
        public String parserVersion;
        public String appVersion;
        public String notificationKey;
        public Recall recall;
        public Media media;
    }

    public static final class Recall {
        public String status;
        public String reason;
        public String inferredBy;
        public float confidence;
        public long recalledAt;
    }

    public static final class Media {
        public String entryName;
        public String mime;
        public String kind;
        public String sha256;
        public long size;
    }

    public static final class Manifest {
        public int format = 1;
        public String app = "Anti-recall";
        public long createdAt;
        public int conversations;
        public int messages;
        public int media;
        public String dataFile = "data.json";
    }
}
