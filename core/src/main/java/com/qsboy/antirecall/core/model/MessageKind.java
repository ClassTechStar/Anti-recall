/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * 消息类型。2023 快照只有纯文本，这里补齐图片/视频/语音/文件等结构化类型。
 */
public enum MessageKind {
    TEXT,
    IMAGE,
    VIDEO,
    VOICE,
    FILE,
    STICKER,
    LINK,
    CARD,
    MINI_PROGRAM,
    RED_PACKET,
    TRANSFER,
    SYSTEM,
    RECALL_NOTICE,
    HIDDEN,
    UNKNOWN
}
