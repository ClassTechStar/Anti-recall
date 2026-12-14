/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * 会话维度。通知层拿不到稳定会话 ID 时，类型只能按解析规则推断。
 */
public enum ConversationType {
    PRIVATE,
    GROUP,
    OFFICIAL,
    TEMP,
    UNKNOWN
}
