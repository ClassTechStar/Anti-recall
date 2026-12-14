/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * 捕获事件：用于把「为什么没抓到」显式化（需求 93/94/95）。
 */
public enum EventType {
    HIDDEN_CONTENT,
    PARSER_FALLBACK,
    CATEGORY_IGNORED,
    MEDIA_UNAVAILABLE,
    RECALL_SUSPECTED,
    PERMISSION_LOST,
    CAPTURE_DROPPED,
    CAPTURE_FAILED
}
