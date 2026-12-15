/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

/**
 * 方案 §5.4 四路信号权重：A 通知更新 0.6 / B 通知移除 0.3 / C 抓屏命中 0.6 / D 多设备同步同 C。
 */
public enum RecallSignalType {
    NOTIFICATION_UPDATED(0.6f),
    NOTIFICATION_REMOVED(0.3f),
    ACCESSIBILITY_TEXT(0.6f),
    SYNC_TEXT(0.6f);

    private final float weight;

    RecallSignalType(float weight) {
        this.weight = weight;
    }

    public float getWeight() {
        return weight;
    }
}
