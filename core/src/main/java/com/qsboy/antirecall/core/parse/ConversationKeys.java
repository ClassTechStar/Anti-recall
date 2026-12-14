/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.util.Hashes;

/**
 * 会话 key 由「包名 + 归一化标题」派生，避免动态表名与非法标识符（P2-2）。
 */
public final class ConversationKeys {

    private static final int LENGTH = 16;

    private ConversationKeys() {
    }

    public static String of(String packageName, String normalizedTitle) {
        return Hashes.sha1Hex(packageName + "|" + (normalizedTitle == null ? "" : normalizedTitle), LENGTH);
    }

    public static String senderKey(String packageName, String conversationKey, String senderName) {
        return Hashes.sha1Hex(packageName + "|" + conversationKey + "|"
                + (senderName == null ? "" : senderName), LENGTH);
    }
}
