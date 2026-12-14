/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.media;

import com.qsboy.antirecall.core.model.MessageKind;

import java.util.List;
import java.util.Set;

/**
 * 媒体路径②的核心关联逻辑：按 mtime 与消息时间做窗口匹配，扩展名白名单 + 大小上限。
 */
public final class MediaSelector {

    public static final long DEFAULT_WINDOW_MS = 5_000L;
    public static final long DEFAULT_MAX_BYTES = 20L * 1024 * 1024;

    private MediaSelector() {
    }

    public static MediaFileInfo select(List<MediaFileInfo> candidates, long messageTime,
                                       Set<String> allowedExtensions, long maxBytes,
                                       long windowMs) {
        if (candidates == null || candidates.isEmpty() || messageTime <= 0) {
            return null;
        }
        MediaFileInfo best = null;
        long bestDistance = Long.MAX_VALUE;
        for (MediaFileInfo candidate : candidates) {
            if (candidate == null || candidate.getSize() <= 0 || candidate.getSize() > maxBytes) {
                continue;
            }
            if (allowedExtensions != null && !allowedExtensions.contains(candidate.extension())) {
                continue;
            }
            long distance = Math.abs(candidate.getLastModified() - messageTime);
            if (distance > windowMs) {
                continue;
            }
            if (best == null || distance < bestDistance
                    || (distance == bestDistance && candidate.getSize() > best.getSize())) {
                best = candidate;
                bestDistance = distance;
            }
        }
        return best;
    }

    public static MediaFileInfo selectForKind(List<MediaFileInfo> candidates, long messageTime,
                                              MessageKind kind) {
        return select(candidates, messageTime, MediaExtensions.allowedFor(kind),
                DEFAULT_MAX_BYTES, DEFAULT_WINDOW_MS);
    }
}
