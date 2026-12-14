/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

/**
 * 从「X撤回了一条消息」文案里解析出的撤回信号。
 */
public final class RecallNotice {

    private final String recallerName;
    private final boolean self;
    private final String rawText;

    public RecallNotice(String recallerName, boolean self, String rawText) {
        this.recallerName = recallerName == null ? "" : recallerName;
        this.self = self;
        this.rawText = rawText;
    }

    public String getRecallerName() {
        return recallerName;
    }

    public boolean isSelf() {
        return self;
    }

    public String getRawText() {
        return rawText;
    }

    public boolean hasRecaller() {
        return !recallerName.isEmpty();
    }
}
