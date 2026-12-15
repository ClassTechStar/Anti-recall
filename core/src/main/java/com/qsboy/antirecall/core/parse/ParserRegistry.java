/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 解析器注册表：支持同包多版本规则（appVer 路由）与未知版本 default 回退（方案 §6/§9）。
 */
public final class ParserRegistry {

    private static final String[] DEFAULT_RESOURCES = {
            "/parsers/generic-2026.1.json",
            "/parsers/wechat-2026.1.json",
            "/parsers/qq-2026.1.json",
            "/parsers/tim-2026.1.json"
    };

    private final Map<String, List<ParserConfig>> byPackage;
    private final ParserConfig generic;

    private ParserRegistry(Map<String, List<ParserConfig>> byPackage, ParserConfig generic) {
        Map<String, List<ParserConfig>> copy = new LinkedHashMap<>();
        for (Map.Entry<String, List<ParserConfig>> entry : byPackage.entrySet()) {
            copy.put(entry.getKey(), Collections.unmodifiableList(new ArrayList<>(entry.getValue())));
        }
        this.byPackage = Collections.unmodifiableMap(copy);
        this.generic = generic;
    }

    public static ParserRegistry loadDefaults() throws IOException {
        List<ParserConfig> configs = new ArrayList<>();
        for (String resource : DEFAULT_RESOURCES) {
            try (InputStream input = ParserRegistry.class.getResourceAsStream(resource)) {
                if (input == null) {
                    throw new IOException("missing parser resource " + resource);
                }
                configs.add(ParserConfig.fromJson(input));
            }
        }
        return of(configs);
    }

    public static ParserRegistry of(List<ParserConfig> configs) throws IOException {
        Map<String, List<ParserConfig>> map = new LinkedHashMap<>();
        ParserConfig generic = null;
        if (configs != null) {
            for (ParserConfig config : configs) {
                if (config == null) {
                    continue;
                }
                if (config.isGeneric()) {
                    generic = config;
                } else {
                    List<ParserConfig> list = map.computeIfAbsent(config.getTargetPackage(),
                            key -> new ArrayList<>());
                    // 同包同版本规则以后出现的为准。
                    list.removeIf(existing -> existing.getVersion().equals(config.getVersion())
                            && sameScope(existing, config));
                    list.add(config);
                }
            }
        }
        if (generic == null) {
            try (InputStream input = ParserRegistry.class.getResourceAsStream(
                    "/parsers/generic-2026.1.json")) {
                if (input == null) {
                    throw new IOException("missing generic parser resource");
                }
                generic = ParserConfig.fromJson(input);
            }
        }
        return new ParserRegistry(map, generic);
    }

    public ParserConfig resolve(String packageName) {
        return resolve(packageName, null).getConfig();
    }

    /**
     * 版本路由：精确 appVer 命中优先；未命中回退该包 default（无版本约束）规则并标记未匹配；
     * 无包级规则时回退 generic 规则（specific=false）。
     */
    public ParserResolution resolve(String packageName, String appVersion) {
        List<ParserConfig> configs = packageName == null ? null : byPackage.get(packageName);
        if (configs == null || configs.isEmpty()) {
            return new ParserResolution(generic, false, true);
        }
        boolean versionKnown = appVersion != null && !appVersion.trim().isEmpty();
        if (versionKnown) {
            for (ParserConfig config : configs) {
                if (config.hasVersionConstraint() && config.matchesAppVersion(appVersion)) {
                    return new ParserResolution(config, true, true);
                }
            }
        }
        ParserConfig fallback = defaultConfig(configs);
        return new ParserResolution(fallback, true, !versionKnown);
    }

    public boolean hasSpecificConfig(String packageName) {
        List<ParserConfig> configs = byPackage.get(packageName);
        return configs != null && !configs.isEmpty();
    }

    public ParserRegistry withOverride(ParserConfig config) throws IOException {
        Map<String, List<ParserConfig>> map = new LinkedHashMap<>();
        for (Map.Entry<String, List<ParserConfig>> entry : byPackage.entrySet()) {
            map.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        ParserConfig nextGeneric = generic;
        if (config.isGeneric()) {
            nextGeneric = config;
        } else {
            List<ParserConfig> list = new ArrayList<>();
            list.add(config);
            map.put(config.getTargetPackage(), list);
        }
        return new ParserRegistry(map, nextGeneric);
    }

    /**
     * 将规则包中的配置覆盖到当前注册表（同包整体替换，未知包保持内置规则）。
     */
    public ParserRegistry withOverrides(List<ParserConfig> overrides) throws IOException {
        Map<String, List<ParserConfig>> map = new LinkedHashMap<>();
        for (Map.Entry<String, List<ParserConfig>> entry : byPackage.entrySet()) {
            map.put(entry.getKey(), new ArrayList<>(entry.getValue()));
        }
        ParserConfig nextGeneric = generic;
        if (overrides != null) {
            Map<String, List<ParserConfig>> grouped = new LinkedHashMap<>();
            for (ParserConfig config : overrides) {
                if (config == null) {
                    continue;
                }
                if (config.isGeneric()) {
                    nextGeneric = config;
                } else {
                    grouped.computeIfAbsent(config.getTargetPackage(), key -> new ArrayList<>())
                            .add(config);
                }
            }
            for (Map.Entry<String, List<ParserConfig>> entry : grouped.entrySet()) {
                // 规则包对同一包整体替换（可包含多版本配置）。
                map.put(entry.getKey(), new ArrayList<>(entry.getValue()));
            }
        }
        return new ParserRegistry(map, nextGeneric);
    }

    public ParserConfig getGeneric() {
        return generic;
    }

    public List<ParserConfig> getAll() {
        List<ParserConfig> all = new ArrayList<>();
        all.add(generic);
        for (List<ParserConfig> list : byPackage.values()) {
            all.addAll(list);
        }
        return Collections.unmodifiableList(all);
    }

    private static ParserConfig defaultConfig(List<ParserConfig> configs) {
        for (ParserConfig config : configs) {
            if (!config.hasVersionConstraint()) {
                return config;
            }
        }
        return configs.get(0);
    }

    private static boolean sameScope(ParserConfig left, ParserConfig right) {
        String a = left.getAppVerPattern();
        String b = right.getAppVerPattern();
        return a == null ? b == null : a.equals(b);
    }
}
