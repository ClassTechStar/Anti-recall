/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

import java.util.Collection;

/**
 * 撤回置信度计算（方案 §5.4）：
 * score = Σsignals 加权 × sender 匹配系数(1.0/0.7) × 时间窗系数(1.0/0.8)；
 * ≥0.8 已撤回，0.5–0.8 疑似，<0.5 仅事件。
 */
public final class RecallScorer {

    public static final float SENDER_MATCH_FACTOR = 1.0f;
    public static final float SENDER_UNKNOWN_FACTOR = 0.7f;
    public static final float TIME_IN_WINDOW_FACTOR = 1.0f;
    public static final float TIME_OUT_WINDOW_FACTOR = 0.8f;

    private RecallScorer() {
    }

    public static float senderFactor(boolean matched) {
        return matched ? SENDER_MATCH_FACTOR : SENDER_UNKNOWN_FACTOR;
    }

    public static float timeFactor(boolean withinWindow) {
        return withinWindow ? TIME_IN_WINDOW_FACTOR : TIME_OUT_WINDOW_FACTOR;
    }

    public static float score(Collection<RecallSignalType> signals, boolean senderMatched,
                              boolean withinWindow) {
        if (signals == null || signals.isEmpty()) {
            return 0f;
        }
        float sum = 0f;
        for (RecallSignalType signal : signals) {
            if (signal != null) {
                sum += signal.getWeight();
            }
        }
        float score = sum * senderFactor(senderMatched) * timeFactor(withinWindow);
        return Math.min(1.0f, score);
    }

    public static RecallStatus status(float score, float recalledThreshold, float suspectThreshold) {
        if (score >= recalledThreshold) {
            return RecallStatus.RECALLED;
        }
        if (score >= suspectThreshold) {
            return RecallStatus.SUSPECTED;
        }
        return RecallStatus.WEAK;
    }

    public static RecallReason primaryReason(Collection<RecallSignalType> signals) {
        if (signals != null) {
            if (signals.contains(RecallSignalType.ACCESSIBILITY_TEXT)) {
                return RecallReason.ACCESSIBILITY_TEXT;
            }
            if (signals.contains(RecallSignalType.SYNC_TEXT)) {
                return RecallReason.SYNC_TEXT;
            }
            if (signals.contains(RecallSignalType.NOTIFICATION_UPDATED)) {
                return RecallReason.NOTIFICATION_UPDATED;
            }
            if (signals.contains(RecallSignalType.NOTIFICATION_REMOVED)) {
                return RecallReason.NOTIFICATION_REMOVED;
            }
        }
        return RecallReason.NOTIFICATION_UPDATED;
    }
}
