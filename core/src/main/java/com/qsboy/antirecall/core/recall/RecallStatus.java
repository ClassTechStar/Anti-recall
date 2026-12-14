/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

public enum RecallStatus {
    /** 置信度 >= 0.8，UI 显示「已撤回」。 */
    RECALLED,
    /** 0.5 <= 置信度 < 0.8，UI 显示「疑似撤回」。 */
    SUSPECTED,
    /** < 0.5，仅作为事件/统计，不进入撤回列表。 */
    WEAK
}
