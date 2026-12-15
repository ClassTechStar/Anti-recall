/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

public enum RecallReason {
    NOTIFICATION_UPDATED,
    NOTIFICATION_REMOVED,
    ACCESSIBILITY_TEXT,
    /** 多设备同步（方案 §5.4 信号 D，与信号 C 同权重）。 */
    SYNC_TEXT
}
