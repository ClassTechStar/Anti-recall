/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.privacy;

import com.qsboy.antirecall.core.util.Hashes;

/**
 * Release 日志脱敏：只输出长度与哈希前缀，永远不输出消息正文（P2-3）。
 */
public final class LogRedactor {

    private LogRedactor() {
    }

    public static String describe(String text) {
        if (text == null) {
            return "null";
        }
        return "len=" + text.length() + " sha=" + Hashes.sha1Hex(text, 8);
    }

    public static String describeSender(String name) {
        if (name == null || name.isEmpty()) {
            return "unknown";
        }
        return "sender#" + Hashes.sha1Hex(name, 6);
    }
}
