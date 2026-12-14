/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

/**
 * 撤回参数。窗口值按方案 §6.4 参数化，具体毫秒数需真机抓样后校准。
 */
public final class RecallConfig {

    private final long privateWindowMs;
    private final long groupWindowMs;
    private final float recalledThreshold;
    private final float suspectThreshold;
    private final int maxRecentPerConversation;
    private final int maxActiveNotifications;

    private RecallConfig(Builder builder) {
        this.privateWindowMs = builder.privateWindowMs;
        this.groupWindowMs = builder.groupWindowMs;
        this.recalledThreshold = builder.recalledThreshold;
        this.suspectThreshold = builder.suspectThreshold;
        this.maxRecentPerConversation = builder.maxRecentPerConversation;
        this.maxActiveNotifications = builder.maxActiveNotifications;
    }

    public long getPrivateWindowMs() {
        return privateWindowMs;
    }

    public long getGroupWindowMs() {
        return groupWindowMs;
    }

    public float getRecalledThreshold() {
        return recalledThreshold;
    }

    public float getSuspectThreshold() {
        return suspectThreshold;
    }

    public int getMaxRecentPerConversation() {
        return maxRecentPerConversation;
    }

    public int getMaxActiveNotifications() {
        return maxActiveNotifications;
    }

    public long windowFor(boolean group) {
        return group ? groupWindowMs : privateWindowMs;
    }

    public static RecallConfig defaults() {
        return builder().build();
    }

    public static Builder builder() {
        return new Builder();
    }

    public static final class Builder {
        private long privateWindowMs = 120_000L;
        private long groupWindowMs = 24 * 60 * 60 * 1000L;
        private float recalledThreshold = 0.8f;
        private float suspectThreshold = 0.5f;
        private int maxRecentPerConversation = 200;
        private int maxActiveNotifications = 64;

        public Builder privateWindowMs(long value) {
            this.privateWindowMs = value;
            return this;
        }

        public Builder groupWindowMs(long value) {
            this.groupWindowMs = value;
            return this;
        }

        public Builder recalledThreshold(float value) {
            this.recalledThreshold = value;
            return this;
        }

        public Builder suspectThreshold(float value) {
            this.suspectThreshold = value;
            return this;
        }

        public Builder maxRecentPerConversation(int value) {
            this.maxRecentPerConversation = value;
            return this;
        }

        public Builder maxActiveNotifications(int value) {
            this.maxActiveNotifications = value;
            return this;
        }

        public RecallConfig build() {
            return new RecallConfig(this);
        }
    }
}
