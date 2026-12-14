/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

import com.qsboy.antirecall.core.parse.ParserConfig;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 撤回文案解析。文案正则来自版本化 parser 配置，不写死在代码里（需求 96）。
 */
public final class RecallTextParser {

    private RecallTextParser() {
    }

    public static RecallNotice parse(ParserConfig config, String text) {
        if (config == null || text == null) {
            return null;
        }
        String normalized = text.replaceAll("\\s+", " ").trim();
        if (normalized.isEmpty()) {
            return null;
        }
        for (Pattern pattern : config.getRecallPatterns()) {
            Matcher matcher = pattern.matcher(normalized);
            if (!matcher.find()) {
                continue;
            }
            String name = matcher.groupCount() >= 1 ? matcher.group(1) : "";
            name = cleanName(name);
            boolean self = config.isSelfName(name);
            if (name.isEmpty() && (normalized.startsWith("你撤回") || normalized.startsWith("You recalled"))) {
                self = true;
            }
            return new RecallNotice(name, self, normalized);
        }
        return null;
    }

    private static String cleanName(String name) {
        if (name == null) {
            return "";
        }
        String cleaned = name.trim();
        cleaned = cleaned.replaceAll("^[\"'“”‘’「」\\[\\]]+", "");
        cleaned = cleaned.replaceAll("[\"'“”‘’「」\\[\\]]+$", "");
        return cleaned.trim();
    }
}
