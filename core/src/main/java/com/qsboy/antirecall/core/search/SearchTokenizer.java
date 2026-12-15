/*
 * Copyright © 2016 - 2026 by JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.search;

/**
 * FTS 索引分词预处理（方案 §6 搜索）。
 *
 * <p>SQLite unicode61 会把连续中文视作一个 token，无法支持子串检索；这里把连续 CJK 字符
 * 逐字用空格分开后再写入 FTS 影子表，查询时同样转换并用短语查询匹配，实现中文子串命中。
 * 英文/数字保持完整单词，前缀匹配交由调用方附加 {@code *}。
 */
public final class SearchTokenizer {

    private SearchTokenizer() {
    }

    /**
     * 将文本转为 FTS 索引里的可检索形式：每个 CJK 字符独立 token，其余按单词保留。
     */
    public static String segment(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder(text.length() * 2);
        boolean lastSpace = true;
        int offset = 0;
        while (offset < text.length()) {
            int cp = text.codePointAt(offset);
            offset += Character.charCount(cp);
            if (Character.isWhitespace(cp)) {
                if (!lastSpace) {
                    builder.append(' ');
                    lastSpace = true;
                }
                continue;
            }
            if (isCjk(cp)) {
                if (!lastSpace) {
                    builder.append(' ');
                }
                builder.appendCodePoint(cp);
                builder.append(' ');
                lastSpace = true;
                continue;
            }
            if (Character.isLetterOrDigit(cp) || cp == '_') {
                builder.appendCodePoint(Character.toLowerCase(cp));
                lastSpace = false;
            } else if (!lastSpace) {
                builder.append(' ');
                lastSpace = true;
            }
        }
        return builder.toString().trim();
    }

    /**
     * 构造 FTS4 MATCH 查询：CJK 查询转为连续短语（"张 三"），英文查询追加前缀匹配（"zhang*"）。
     * 所有 token 通过 AND 组合。
     */
    public static String matchQuery(String query) {
        if (query == null || query.trim().isEmpty()) {
            return "";
        }
        String segmented = segment(query);
        if (segmented.isEmpty()) {
            return "";
        }
        StringBuilder builder = new StringBuilder();
        String[] tokens = segmented.split(" ");
        StringBuilder phrase = new StringBuilder();
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            boolean singleCjk = token.length() == 1 && isCjk(token.charAt(0));
            if (singleCjk) {
                if (phrase.length() > 0) {
                    phrase.append(' ');
                }
                phrase.append(token);
                continue;
            }
            flushPhrase(builder, phrase);
            String escaped = escapeToken(token);
            if (escaped.isEmpty()) {
                continue;
            }
            if (builder.length() > 0) {
                builder.append(' ');
            }
            builder.append(escaped).append('*');
        }
        flushPhrase(builder, phrase);
        return builder.toString();
    }

    public static boolean isCjk(int codepoint) {
        return (codepoint >= 0x4E00 && codepoint <= 0x9FFF)
                || (codepoint >= 0x3400 && codepoint <= 0x4DBF)
                || (codepoint >= 0xF900 && codepoint <= 0xFAFF);
    }

    private static void flushPhrase(StringBuilder builder, StringBuilder phrase) {
        if (phrase.length() == 0) {
            return;
        }
        if (builder.length() > 0) {
            builder.append(' ');
        }
        builder.append('"').append(phrase).append('"');
        phrase.setLength(0);
    }

    private static String escapeToken(String token) {
        // FTS4 查询语法保留字符需避免注入/语法错误。
        return token.replaceAll("[^\\p{L}\\p{N}_]", "");
    }
}
