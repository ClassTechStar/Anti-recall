/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

/**
 * 自适应撤回阈值（方案 §6/§12）：初值 0.8，误报率 > 2% 自动上调 0.05，上限 0.95。
 * 为避免冷启动少量样本误触发，至少累计 {@link #MIN_SAMPLES} 条反馈后才调整。
 */
public final class AdaptiveRecallThreshold {

    public static final float BASE_THRESHOLD = 0.8f;
    public static final float STEP = 0.05f;
    public static final float MAX_FALSE_POSITIVE_RATE = 0.02f;
    public static final float MAX_THRESHOLD = 0.95f;
    public static final int MIN_SAMPLES = 20;

    private AdaptiveRecallThreshold() {
    }

    public static float nextThreshold(float current, int decided, int falsePositives) {
        float safeCurrent = clamp(current <= 0f ? BASE_THRESHOLD : current);
        if (decided < MIN_SAMPLES) {
            return safeCurrent;
        }
        float rate = Math.max(0, falsePositives) / (float) decided;
        if (rate > MAX_FALSE_POSITIVE_RATE) {
            return clamp(safeCurrent + STEP);
        }
        return safeCurrent;
    }

    public static float clamp(float threshold) {
        if (threshold < BASE_THRESHOLD) {
            return BASE_THRESHOLD;
        }
        if (threshold > MAX_THRESHOLD) {
            return MAX_THRESHOLD;
        }
        return threshold;
    }
}
