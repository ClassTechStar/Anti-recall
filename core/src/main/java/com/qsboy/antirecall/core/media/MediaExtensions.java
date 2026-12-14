/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.media;

import com.qsboy.antirecall.core.model.MessageKind;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * 媒体扩展名白名单（需求 105）。未知类型使用全部白名单，但仍受大小上限约束。
 */
public final class MediaExtensions {

    public static final Set<String> IMAGE = setOf(
            "jpg", "jpeg", "png", "gif", "webp", "heic", "heif", "bmp");
    public static final Set<String> VIDEO = setOf(
            "mp4", "3gp", "mkv", "webm", "mov", "m4v");
    public static final Set<String> VOICE = setOf(
            "amr", "m4a", "mp3", "ogg", "wav", "silk", "aac", "opus");
    public static final Set<String> FILE = setOf(
            "pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx",
            "zip", "rar", "7z", "csv", "md");

    private static final Set<String> ALL;

    static {
        Set<String> all = new LinkedHashSet<>();
        all.addAll(IMAGE);
        all.addAll(VIDEO);
        all.addAll(VOICE);
        all.addAll(FILE);
        ALL = Collections.unmodifiableSet(all);
    }

    private MediaExtensions() {
    }

    public static Set<String> allowedFor(MessageKind kind) {
        if (kind == null) {
            return ALL;
        }
        switch (kind) {
            case IMAGE:
                return IMAGE;
            case VIDEO:
                return VIDEO;
            case VOICE:
                return VOICE;
            case FILE:
            case LINK:
            case CARD:
            case MINI_PROGRAM:
                return FILE;
            default:
                return ALL;
        }
    }

    public static boolean isMediaKind(MessageKind kind) {
        return kind == MessageKind.IMAGE || kind == MessageKind.VIDEO
                || kind == MessageKind.VOICE || kind == MessageKind.FILE;
    }

    private static Set<String> setOf(String... values) {
        return Collections.unmodifiableSet(new HashSet<>(Arrays.asList(values)));
    }
}
