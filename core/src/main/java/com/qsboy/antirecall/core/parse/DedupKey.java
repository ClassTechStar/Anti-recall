/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.util.Hashes;

/**
 * 去重键：sha1(pkg|convKey|senderKey|text|ts/10000)。
 * 10 秒时间桶保证同一条消息被反复推送（通知更新）只入库一次。
 */
public final class DedupKey {

    private static final long BUCKET_MS = 10_000L;

    private DedupKey() {
    }

    public static String of(String packageName, String conversationKey, String senderKey,
                            String text, long timestamp) {
        long bucket = timestamp <= 0 ? 0 : timestamp / BUCKET_MS;
        String raw = packageName + "|" + conversationKey + "|" + senderKey + "|"
                + TextNormalizer.normalize(text) + "|" + bucket;
        return Hashes.sha1Hex(raw);
    }
}
