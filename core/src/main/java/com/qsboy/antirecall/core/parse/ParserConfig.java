/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.google.gson.Gson;
import com.google.gson.JsonSyntaxException;
import com.qsboy.antirecall.core.model.MessageKind;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 版本化解析规则（方案 §6.2）。规则来自 JSON，可内置、可导入、可随目标 App 升级替换，
 * 避免把「字段取法 / 撤回文案」写死在代码里。
 */
public final class ParserConfig {

    public static final String TARGET_ANY = "*";

    private final String id;
    private final String version;
    private final String targetPackage;
    private final String displayName;

    private final Pattern groupTitlePattern;
    private final Pattern groupCountSuffixPattern;
    private final Pattern senderPrefixPattern;
    private final List<Pattern> hiddenPatterns;
    private final List<Pattern> recallPatterns;
    private final List<Pattern> systemPatterns;
    private final List<KindPattern> kindPatterns;
    private final Set<String> selfNames;
    private final Set<String> allowedCategories;
    private final int maxMessagesPerNotification;

    private ParserConfig(Json json) {
        this.id = require(json.id, "id");
        this.version = require(json.version, "version");
        this.targetPackage = require(json.targetPackage, "targetPackage");
        this.displayName = json.displayName == null ? targetPackage : json.displayName;
        this.groupTitlePattern = compileOptional(json.groupTitlePattern, "groupTitlePattern");
        this.groupCountSuffixPattern = compileOptional(json.groupCountSuffixPattern, "groupCountSuffixPattern");
        this.senderPrefixPattern = compileOptional(json.senderPrefixPattern, "senderPrefixPattern",
                Pattern.DOTALL);
        this.hiddenPatterns = compileAll(json.hiddenTextPatterns, "hiddenTextPatterns");
        this.recallPatterns = compileAll(json.recallTextPatterns, "recallTextPatterns");
        this.systemPatterns = compileAll(json.systemPatterns, "systemPatterns");
        this.kindPatterns = compileKinds(json.kindPatterns);
        this.selfNames = Collections.unmodifiableSet(new LinkedHashSet<>(
                json.selfNames == null ? Collections.emptyList() : json.selfNames));
        this.allowedCategories = Collections.unmodifiableSet(new LinkedHashSet<>(
                json.allowedCategories == null ? Collections.emptyList() : json.allowedCategories));
        this.maxMessagesPerNotification = json.maxMessagesPerNotification == null || json.maxMessagesPerNotification <= 0
                ? 10 : json.maxMessagesPerNotification;
    }

    public static ParserConfig fromJson(InputStream inputStream) throws IOException {
        try (Reader reader = new InputStreamReader(inputStream, StandardCharsets.UTF_8)) {
            return fromJson(reader);
        }
    }

    public static ParserConfig fromJson(Reader reader) throws IOException {
        try {
            Json json = new Gson().fromJson(reader, Json.class);
            if (json == null) {
                throw new IOException("empty parser config");
            }
            return new ParserConfig(json);
        } catch (JsonSyntaxException e) {
            throw new IOException("invalid parser config JSON", e);
        }
    }

    public String getId() {
        return id;
    }

    public String getVersion() {
        return version;
    }

    public String getTargetPackage() {
        return targetPackage;
    }

    public String getDisplayName() {
        return displayName;
    }

    public List<Pattern> getRecallPatterns() {
        return recallPatterns;
    }

    public int getMaxMessagesPerNotification() {
        return maxMessagesPerNotification;
    }

    public boolean isGeneric() {
        return TARGET_ANY.equals(targetPackage);
    }

    /**
     * 去掉「群名(3)」这类成员数后缀，避免同群因人数变化产生不同 conversationKey。
     */
    public String normalizeTitle(String rawTitle) {
        if (rawTitle == null) {
            return "";
        }
        String title = rawTitle.replace('\n', ' ').trim();
        if (groupCountSuffixPattern != null) {
            String previous;
            do {
                previous = title;
                title = groupCountSuffixPattern.matcher(title).replaceFirst("").trim();
            } while (!title.equals(previous));
        }
        return title.replaceAll("\\s{2,}", " ");
    }

    public boolean isGroupTitle(String title) {
        return title != null && groupTitlePattern != null && groupTitlePattern.matcher(title).matches();
    }

    public SenderSplit splitSender(String text) {
        if (text == null || text.isEmpty() || senderPrefixPattern == null) {
            return SenderSplit.NO_SPLIT;
        }
        Matcher matcher = senderPrefixPattern.matcher(text);
        if (!matcher.matches()) {
            return SenderSplit.NO_SPLIT;
        }
        String name = matcher.group(1);
        String body = matcher.group(2);
        if (name == null || body == null) {
            return SenderSplit.NO_SPLIT;
        }
        name = name.trim();
        if (name.isEmpty() || name.length() > 24
                || name.toLowerCase(Locale.ROOT).contains("http")
                || name.matches("\\d{1,2}")) {
            return SenderSplit.NO_SPLIT;
        }
        body = body.trim();
        if (body.isEmpty()) {
            return SenderSplit.NO_SPLIT;
        }
        return new SenderSplit(name, body);
    }

    public boolean isHiddenPlaceholder(String text) {
        return matchesAny(hiddenPatterns, text);
    }

    public boolean isRecallText(String text) {
        return matchesAny(recallPatterns, text);
    }

    public boolean isSystemText(String text) {
        return matchesAny(systemPatterns, text);
    }

    public boolean isSelfName(String name) {
        return name != null && selfNames.contains(name.trim());
    }

    public boolean isAllowedCategory(String category) {
        return category == null || category.isEmpty() || allowedCategories.contains(category);
    }

    public MessageKind inferKind(String text, String mimeType, String dataUri) {
        if (mimeType != null) {
            String mime = mimeType.toLowerCase(Locale.ROOT);
            if (mime.startsWith("image/")) {
                return MessageKind.IMAGE;
            }
            if (mime.startsWith("video/")) {
                return MessageKind.VIDEO;
            }
            if (mime.startsWith("audio/")) {
                return MessageKind.VOICE;
            }
            if (mime.startsWith("application/")) {
                return MessageKind.FILE;
            }
        }
        if (text != null) {
            for (KindPattern kindPattern : kindPatterns) {
                if (kindPattern.pattern.matcher(text).find()) {
                    return kindPattern.kind;
                }
            }
            if (isSystemText(text)) {
                return MessageKind.SYSTEM;
            }
        }
        if (dataUri != null && !dataUri.isEmpty()) {
            return MessageKind.UNKNOWN;
        }
        return MessageKind.TEXT;
    }

    private static boolean matchesAny(List<Pattern> patterns, String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        for (Pattern pattern : patterns) {
            if (pattern.matcher(text.trim()).matches()) {
                return true;
            }
        }
        return false;
    }

    private static String require(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("parser config missing " + field);
        }
        return value;
    }

    private static Pattern compileOptional(String expression, String field) {
        return compileOptional(expression, field, 0);
    }

    private static Pattern compileOptional(String expression, String field, int flags) {
        if (expression == null || expression.isEmpty()) {
            return null;
        }
        try {
            return Pattern.compile(expression, flags);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("invalid " + field, e);
        }
    }

    private static List<Pattern> compileAll(List<String> expressions, String field) {
        if (expressions == null || expressions.isEmpty()) {
            return Collections.emptyList();
        }
        List<Pattern> patterns = new ArrayList<>(expressions.size());
        for (String expression : expressions) {
            patterns.add(compileOptional(expression, field));
        }
        return Collections.unmodifiableList(patterns);
    }

    private static List<KindPattern> compileKinds(List<KindPatternJson> json) {
        if (json == null || json.isEmpty()) {
            return Collections.emptyList();
        }
        List<KindPattern> patterns = new ArrayList<>(json.size());
        for (KindPatternJson item : json) {
            if (item == null || item.kind == null || item.pattern == null) {
                continue;
            }
            MessageKind kind;
            try {
                kind = MessageKind.valueOf(item.kind.trim().toUpperCase(Locale.ROOT));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("unknown MessageKind: " + item.kind, e);
            }
            patterns.add(new KindPattern(kind, Pattern.compile(item.pattern)));
        }
        return Collections.unmodifiableList(patterns);
    }

    private static final class KindPattern {
        private final MessageKind kind;
        private final Pattern pattern;

        private KindPattern(MessageKind kind, Pattern pattern) {
            this.kind = kind;
            this.pattern = pattern;
        }
    }

    private static final class KindPatternJson {
        private String kind;
        private String pattern;
    }

    private static final class Json {
        private String id;
        private String version;
        private String targetPackage;
        private String displayName;
        private String groupTitlePattern;
        private String groupCountSuffixPattern;
        private String senderPrefixPattern;
        private List<String> hiddenTextPatterns;
        private List<String> recallTextPatterns;
        private List<String> systemPatterns;
        private List<String> selfNames;
        private List<String> allowedCategories;
        private List<KindPatternJson> kindPatterns;
        private Integer maxMessagesPerNotification;
    }
}
