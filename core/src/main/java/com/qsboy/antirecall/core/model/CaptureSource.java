/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.model;

/**
 * 捕获来源，用于统计不同路径的成功率（需求 95）。
 */
public enum CaptureSource {
    NOTIFICATION,
    ACCESSIBILITY,
    MEDIA,
    IMPORT
}
