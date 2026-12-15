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
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * 版本化解析规则（方案 §6/§10）。规则来自 JSON，可内置、可导入、可随目标 App 升级替换，
 * 避免把「字段取法 / 撤回文案」写死在代码里。
 *
 * <p>同时兼容旧版字段（targetPackage/version/kindPatterns）与 §10 规则包紧凑格式
 * （pkg/ver/appVer/senderSplit/groupRule/recallText/kinds/mediaDirs）。
 */
public final class ParserConfig {

    public static final String TARGET_ANY = "*";
    private static final Pattern DEFAULT_STRIP_PREFIX = Pattern.compile("^\\[\\d+\\s*条?\\]\\s*");
    private static final Pattern GROUP_COUNT_SUFFIX = Pattern.compile("[（(]\\d+[)）]$");

    private final String id;
    private final String version;
    private final String targetPackage;
    private final String displayName;
    private final String appVerPattern;
    private final Pattern appVerMatcher;

    private final Pattern groupTitlePattern;
    private final Pattern groupCountSuffixPattern;
    private final List<String> groupTitleHints;
    private final boolean senderNeTitleIsGroup;
    private final Pattern senderPrefixPattern;
    private final Pattern stripPrefixPattern;
    private final boolean digitGuard;
    private final boolean requireSenderPrefix;
    private final List<Pattern> hiddenPatterns;
    private final List<Pattern> recallPatterns;
    private final List<Pattern> systemPatterns;
    private final List<KindPattern> kindPatterns;
    private final Set<String> selfNames;
    private final Set<String> allowedCategories;
    private final int maxMessagesPerNotification;
    private final String mediaDirTemplate;

    private ParserConfig(Json json) {
        this.targetPackage = require(firstNonBlank(json.targetPackage, json.pkg), "targetPackage");
        this.version = require(firstNonBlank(json.version,
                json.ver == null ? null : String.valueOf(json.ver)), "version");
        String fallbackId = targetPackage + "-" + version;
        this.id = require(firstNonBlank(json.id, fallbackId), "id");
        this.displayName = json.displayName == null ? targetPackage : json.displayName;

        String appVer = firstNonBlank(json.appVer, json.appVerPattern);
        this.appVerPattern = appVer == null || appVer.isEmpty() ? null : appVer;
        this.appVerMatcher = compileVersionMatcher(appVer, "appVer");

        this.groupTitlePattern = compileOptional(json.groupTitlePattern, "groupTitlePattern");
        this.groupCountSuffixPattern = compileOptional(json.groupCountSuffixPattern,
                "groupCountSuffixPattern");

        List<String> hints = new ArrayList<>();
        if (json.groupTitleHints != null) {
            hints.addAll(json.groupTitleHints);
        }
        if (json.groupRule != null && json.groupRule.titleHints != null) {
            hints.addAll(json.groupRule.titleHints);
        }
        this.groupTitleHints = Collections.unmodifiableList(new ArrayList<>(new LinkedHashSet<>(hints)));
        this.senderNeTitleIsGroup = json.groupRule == null || json.groupRule.senderNeTitle == null
                || json.groupRule.senderNeTitle;

        String senderSplitPattern = json.senderPrefixPattern;
        String stripPrefix = null;
        boolean digitGuardEnabled = true;
        boolean strictSenderRequired = json.requireSenderPrefix != null && json.requireSenderPrefix;
        if (json.senderSplit != null) {
            if (senderSplitPattern == null || senderSplitPattern.isEmpty()) {
                senderSplitPattern = buildSenderPattern(json.senderSplit);
            }
            stripPrefix = emptyToNull(json.senderSplit.stripPrefix);
            digitGuardEnabled = json.senderSplit.digitGuard == null || json.senderSplit.digitGuard;
            if (json.senderSplit.requireSenderPrefix != null) {
                strictSenderRequired = json.senderSplit.requireSenderPrefix;
            }
        }
        this.requireSenderPrefix = strictSenderRequired;
        this.senderPrefixPattern = compileOptional(senderSplitPattern, "senderPrefixPattern",
                Pattern.DOTALL);
        this.stripPrefixPattern = stripPrefix == null ? DEFAULT_STRIP_PREFIX
                : compileOptional(stripPrefix, "senderSplit.stripPrefix");
        this.digitGuard = digitGuardEnabled;

        this.hiddenPatterns = compileAll(json.hiddenTextPatterns, "hiddenTextPatterns");
        List<String> recallExpressions = json.recallTextPatterns == null
                ? new ArrayList<>() : new ArrayList<>(json.recallTextPatterns);
        if (json.recallText != null && !json.recallText.trim().isEmpty()) {
            recallExpressions.add(json.recallText);
        }
        this.recallPatterns = compileAll(recallExpressions, "recallTextPatterns");
        this.systemPatterns = compileAll(json.systemPatterns, "systemPatterns");
        this.kindPatterns = compileKinds(json.kindPatterns, json.kinds);
        this.selfNames = Collections.unmodifiableSet(new LinkedHashSet<>(
                json.selfNames == null ? Collections.emptyList() : json.selfNames));
        this.allowedCategories = Collections.unmodifiableSet(new LinkedHashSet<>(
                json.allowedCategories == null ? Collections.emptyList() : json.allowedCategories));
        this.maxMessagesPerNotification = json.maxMessagesPerNotification == null
                || json.maxMessagesPerNotification <= 0
                ? 10 : json.maxMessagesPerNotification;
        this.mediaDirTemplate = json.mediaDirs == null ? null : emptyToNull(json.mediaDirs.template);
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

    public String getAppVerPattern() {
        return appVerPattern;
    }

    public String getMediaDirTemplate() {
        return mediaDirTemplate;
    }

    /**
     * 严格模式：纯文本通知必须能切出发送者，否则视为精确规则未命中（触发模糊回退）。
     */
    public boolean requiresSenderPrefix() {
        return requireSenderPrefix;
    }

    public boolean hasVersionConstraint() {
        return appVerPattern != null;
    }

    /**
     * 版本路由：null/空版本视为未知但兼容（保持默认置信度）；有版本号时按 glob 匹配。
     */
    public boolean matchesAppVersion(String appVersion) {
        if (appVerMatcher == null) {
            return true;
        }
        if (appVersion == null || appVersion.trim().isEmpty()) {
            return true;
        }
        return appVerMatcher.matcher(appVersion.trim()).matches();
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
        if (title == null || title.isEmpty()) {
            return false;
        }
        if (groupTitlePattern != null && groupTitlePattern.matcher(title).matches()) {
            return true;
        }
        if (GROUP_COUNT_SUFFIX.matcher(title).find()) {
            return true;
        }
        for (String hint : groupTitleHints) {
            if (hint != null && !hint.isEmpty() && title.contains(hint)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 方案 §6 群判定：标题特征 ∥ 发送者≠会话标题（senderNeTitle）。
     */
    public boolean isGroupBySender(String title, String senderName) {
        if (isGroupTitle(title)) {
            return true;
        }
        return senderNeTitleIsGroup && senderName != null && !senderName.isEmpty()
                && !senderName.equalsIgnoreCase(title == null ? "" : title);
    }

    public SenderSplit splitSender(String text) {
        if (text == null || text.isEmpty()) {
            return SenderSplit.NO_SPLIT;
        }
        String candidate = stripPrefix(text);
        if (senderPrefixPattern == null) {
            return SenderSplit.NO_SPLIT;
        }
        Matcher matcher = senderPrefixPattern.matcher(candidate);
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
                || name.toLowerCase(Locale.ROOT).contains("http")) {
            return SenderSplit.NO_SPLIT;
        }
        if (digitGuard && isNumericLike(name)) {
            // 数字守卫：时间（12:30）、比分（3:2）、日期等前缀不当作发送者。
            return SenderSplit.NO_SPLIT;
        }
        if (digitGuard && looksLikeTimeSplit(name, body.trim())) {
            // 例：「晚上 8:30 见」中的冒号是时间分隔符，不能切成发送者「晚上 8」。
            return SenderSplit.NO_SPLIT;
        }
        body = stripMessagePrefix(body).trim();
        if (body.isEmpty()) {
            return SenderSplit.NO_SPLIT;
        }
        return new SenderSplit(name, body);
    }

    /**
     * 去掉开头的 [N] / [N条] 折叠计数前缀（方案 §6）。
     */
    public String stripMessagePrefix(String text) {
        if (text == null) {
            return "";
        }
        String result = stripPrefix(text);
        if (stripPrefixPattern != null) {
            String previous;
            do {
                previous = result;
                result = stripPrefixPattern.matcher(result).replaceFirst("");
            } while (!result.equals(previous));
        }
        return result;
    }

    private String stripPrefix(String text) {
        String result = text;
        String previous;
        do {
            previous = result;
            result = DEFAULT_STRIP_PREFIX.matcher(result).replaceFirst("");
        } while (!result.equals(previous));
        return result;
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
        // allowedCategories 未配置（空集合）表示不限制；§10 紧凑规则包即省略该字段。
        return category == null || category.isEmpty()
                || allowedCategories.isEmpty() || allowedCategories.contains(category);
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

    private static boolean isNumericLike(String name) {
        String trimmed = name.trim();
        return trimmed.matches("\\d+([:：./\\-]\\d+)*");
    }

    private static boolean looksLikeTimeSplit(String name, String body) {
        boolean nameEndsWithDigits = name.matches("^(?:.*\\D)?\\d{1,2}$");
        return nameEndsWithDigits && body.matches("^\\d{2}.*");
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

    private static String buildSenderPattern(SenderSplitJson split) {
        List<String> separators = split.sep == null || split.sep.isEmpty()
                ? java.util.Arrays.asList(":", "：") : split.sep;
        StringBuilder sepGroup = new StringBuilder("(?:");
        for (int i = 0; i < separators.size(); i++) {
            if (i > 0) {
                sepGroup.append('|');
            }
            sepGroup.append(Pattern.quote(separators.get(i)));
        }
        sepGroup.append(')');
        return "^(?:\\[\\d+\\s*条?\\]\\s*)?([^:：\\n]{1,24})"
                + sepGroup + "\\s*(.+)$";
    }

    private static Pattern compileVersionMatcher(String expression, String field) {
        if (expression == null || expression.isEmpty()) {
            return null;
        }
        StringBuilder regex = new StringBuilder();
        String[] parts = expression.split("\\*", -1);
        for (int i = 0; i < parts.length; i++) {
            if (i > 0) {
                regex.append(".*");
            }
            if (!parts[i].isEmpty()) {
                regex.append(Pattern.quote(parts[i]));
            }
        }
        try {
            return Pattern.compile("^" + regex + "$");
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("invalid " + field, e);
        }
    }

    private static String require(String value, String field) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException("parser config missing " + field);
        }
        return value.trim();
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
            Pattern pattern = compileOptional(expression, field);
            if (pattern != null) {
                patterns.add(pattern);
            }
        }
        return Collections.unmodifiableList(patterns);
    }

    private static List<KindPattern> compileKinds(List<KindPatternJson> json, Map<String, String> kinds) {
        List<KindPattern> patterns = new ArrayList<>();
        if (json != null) {
            for (KindPatternJson item : json) {
                if (item == null || item.kind == null || item.pattern == null) {
                    continue;
                }
                patterns.add(new KindPattern(parseKind(item.kind), compilePattern(item.pattern, "kindPatterns")));
            }
        }
        if (kinds != null) {
            for (Map.Entry<String, String> entry : kinds.entrySet()) {
                if (entry.getKey() == null || entry.getValue() == null) {
                    continue;
                }
                MessageKind kind = kindFromPackKey(entry.getKey());
                if (kind != null) {
                    patterns.add(new KindPattern(kind, compilePattern(entry.getValue(), "kinds")));
                }
            }
        }
        return Collections.unmodifiableList(patterns);
    }

    private static MessageKind parseKind(String value) {
        try {
            return MessageKind.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("unknown MessageKind: " + value, e);
        }
    }

    private static MessageKind kindFromPackKey(String key) {
        switch (key.trim()) {
            case "redPacket":
                return MessageKind.RED_PACKET;
            case "transfer":
                return MessageKind.TRANSFER;
            case "image":
                return MessageKind.IMAGE;
            case "video":
                return MessageKind.VIDEO;
            case "voice":
                return MessageKind.VOICE;
            case "file":
                return MessageKind.FILE;
            case "sticker":
                return MessageKind.STICKER;
            case "link":
                return MessageKind.LINK;
            case "card":
                return MessageKind.CARD;
            case "miniProgram":
                return MessageKind.MINI_PROGRAM;
            case "system":
                return MessageKind.SYSTEM;
            default:
                return null;
        }
    }

    private static Pattern compilePattern(String expression, String field) {
        try {
            return Pattern.compile(expression);
        } catch (PatternSyntaxException e) {
            throw new IllegalArgumentException("invalid " + field, e);
        }
    }

    private static String firstNonBlank(String... values) {
        if (values != null) {
            for (String value : values) {
                if (value != null && !value.trim().isEmpty()) {
                    return value.trim();
                }
            }
        }
        return null;
    }

    private static String emptyToNull(String value) {
        return value == null || value.trim().isEmpty() ? null : value.trim();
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

    private static final class SenderSplitJson {
        private List<String> sep;
        private Boolean digitGuard;
        private String stripPrefix;
        private Boolean requireSenderPrefix;
    }

    private static final class GroupRuleJson {
        private List<String> titleHints;
        private Boolean senderNeTitle;
    }

    private static final class MediaDirsJson {
        private String template;
    }

    private static final class Json {
        private String id;
        private String version;
        private Integer ver;
        private String targetPackage;
        private String pkg;
        private String displayName;
        private String appVer;
        private String appVerPattern;
        private String groupTitlePattern;
        private String groupCountSuffixPattern;
        private List<String> groupTitleHints;
        private String senderPrefixPattern;
        private Boolean requireSenderPrefix;
        private SenderSplitJson senderSplit;
        private GroupRuleJson groupRule;
        private MediaDirsJson mediaDirs;
        private List<String> hiddenTextPatterns;
        private List<String> recallTextPatterns;
        private String recallText;
        private List<String> systemPatterns;
        private List<String> selfNames;
        private List<String> allowedCategories;
        private List<KindPatternJson> kindPatterns;
        private Map<String, String> kinds;
        private Integer maxMessagesPerNotification;
    }
}
