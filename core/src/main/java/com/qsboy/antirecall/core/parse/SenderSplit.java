/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

/**
 * 「发送者: 内容」启发式拆分结果。
 */
public final class SenderSplit {

    public static final SenderSplit NO_SPLIT = new SenderSplit("", "");

    private final String senderName;
    private final String body;

    public SenderSplit(String senderName, String body) {
        this.senderName = senderName == null ? "" : senderName;
        this.body = body == null ? "" : body;
    }

    public String getSenderName() {
        return senderName;
    }

    public String getBody() {
        return body;
    }

    public boolean matched() {
        return !senderName.isEmpty();
    }
}
