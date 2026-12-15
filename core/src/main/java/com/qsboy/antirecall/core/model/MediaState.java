/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * 媒体三态（方案 §5.5）：抓到并落盘 / 媒体未存 / 抓不到或超限。
 */
public enum MediaState {
    OK,
    MISSING,
    TOO_LARGE
}
