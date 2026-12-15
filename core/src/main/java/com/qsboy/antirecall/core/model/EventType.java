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
    CAPTURE_FAILED,
    /** 精确解析规则未产出消息（方案 §6 规则模糊回退）。 */
    PARSER_MISS,
    /** 已回退到 default/通用规则，置信度降档。 */
    RULE_FALLBACK,
    /** 连续 PARSER_MISS 触发规则包更新检查（方案 §6/§12）。 */
    RULE_CHECK_TRIGGERED
}
