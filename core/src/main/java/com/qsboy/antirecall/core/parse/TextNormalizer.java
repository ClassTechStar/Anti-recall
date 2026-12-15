/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

/**
 * 文本规范化与近似重复判定（方案 §6）。
 *
 * <p>规范化用于去重键与搜索索引：全角转半角、移除零宽字符、压缩空白、emoji 统一为占位符。
 * 近似重复：同会话同发送者下，编辑距离 ≤ 2 视为重复；为避免把短消息（如 "message-1"/"message-2"）
 * 误判为重复，仅对长度 ≥ {@link #NEAR_DUPLICATE_MIN_LENGTH} 的文本启用。
 */
public final class TextNormalizer {

    public static final int NEAR_DUPLICATE_MAX_DISTANCE = 2;
    public static final int NEAR_DUPLICATE_MIN_LENGTH = 16;
    private static final String EMOJI_PLACEHOLDER = "[emoji]";

    private TextNormalizer() {
    }

    public static String normalize(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(text.length());
        int offset = 0;
        while (offset < text.length()) {
            int codepoint = text.codePointAt(offset);
            offset += Character.charCount(codepoint);
            if (isZeroWidth(codepoint)) {
                continue;
            }
            if (codepoint == '\u3000') {
                builder.append(' ');
            } else if (codepoint >= 0xFF01 && codepoint <= 0xFF5E) {
                builder.append((char) (codepoint - 0xFEE0));
            } else if (isVariationSelector(codepoint)) {
                // 变体选择符不改变表情语义，直接丢弃。
            } else if (isEmoji(codepoint)) {
                builder.append(EMOJI_PLACEHOLDER);
            } else {
                builder.appendCodePoint(codepoint);
            }
        }
        return builder.toString().replaceAll("\\s+", " ").trim();
    }

    public static boolean isNearDuplicate(String left, String right) {
        String a = normalize(left);
        String b = normalize(right);
        if (a.isEmpty() || b.isEmpty()) {
            return false;
        }
        if (a.equals(b)) {
            return true;
        }
        if (a.length() < NEAR_DUPLICATE_MIN_LENGTH || b.length() < NEAR_DUPLICATE_MIN_LENGTH) {
            return false;
        }
        if (Math.abs(a.length() - b.length()) > NEAR_DUPLICATE_MAX_DISTANCE) {
            return false;
        }
        return editDistance(a, b, NEAR_DUPLICATE_MAX_DISTANCE) <= NEAR_DUPLICATE_MAX_DISTANCE;
    }

    /**
     * 按码点计算 Levenshtein 距离；超过 maxDistance 时提前返回 maxDistance + 1。
     */
    public static int editDistance(String left, String right, int maxDistance) {
        if (left == null) {
            left = "";
        }
        if (right == null) {
            right = "";
        }
        int[] a = left.codePoints().toArray();
        int[] b = right.codePoints().toArray();
        if (Math.abs(a.length - b.length) > maxDistance) {
            return maxDistance + 1;
        }
        int[] previous = new int[b.length + 1];
        int[] current = new int[b.length + 1];
        for (int j = 0; j <= b.length; j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length; i++) {
            current[0] = i;
            int rowMin = current[0];
            for (int j = 1; j <= b.length; j++) {
                int cost = a[i - 1] == b[j - 1] ? 0 : 1;
                current[j] = Math.min(Math.min(current[j - 1] + 1, previous[j] + 1),
                        previous[j - 1] + cost);
                rowMin = Math.min(rowMin, current[j]);
            }
            if (rowMin > maxDistance) {
                return maxDistance + 1;
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        return previous[b.length];
    }

    private static boolean isZeroWidth(int codepoint) {
        return codepoint == 0x200B || codepoint == 0x200C || codepoint == 0x200D
                || codepoint == 0xFEFF || codepoint == 0x2060;
    }

    private static boolean isVariationSelector(int codepoint) {
        return (codepoint >= 0xFE00 && codepoint <= 0xFE0F)
                || (codepoint >= 0xE0100 && codepoint <= 0xE01EF);
    }

    private static boolean isEmoji(int codepoint) {
        return (codepoint >= 0x1F000 && codepoint <= 0x1FAFF)
                || (codepoint >= 0x2600 && codepoint <= 0x27BF)
                || (codepoint >= 0x1F1E6 && codepoint <= 0x1F1FF);
    }
}
