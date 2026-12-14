/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 解析器注册表：精确包名优先，未知包名回落到 generic 规则。
 */
public final class ParserRegistry {

    private static final String[] DEFAULT_RESOURCES = {
            "/parsers/generic-2026.1.json",
            "/parsers/wechat-2026.1.json",
            "/parsers/qq-2026.1.json",
            "/parsers/tim-2026.1.json"
    };

    private final Map<String, ParserConfig> byPackage;
    private final ParserConfig generic;

    private ParserRegistry(Map<String, ParserConfig> byPackage, ParserConfig generic) {
        this.byPackage = Collections.unmodifiableMap(new LinkedHashMap<>(byPackage));
        this.generic = generic;
    }

    public static ParserRegistry loadDefaults() throws IOException {
        Map<String, ParserConfig> configs = new LinkedHashMap<>();
        ParserConfig generic = null;
        for (String resource : DEFAULT_RESOURCES) {
            try (InputStream input = ParserRegistry.class.getResourceAsStream(resource)) {
                if (input == null) {
                    throw new IOException("missing parser resource " + resource);
                }
                ParserConfig config = ParserConfig.fromJson(input);
                if (config.isGeneric()) {
                    generic = config;
                } else {
                    configs.put(config.getTargetPackage(), config);
                }
            }
        }
        if (generic == null) {
            throw new IOException("generic parser config is required");
        }
        return new ParserRegistry(configs, generic);
    }

    public static ParserRegistry of(List<ParserConfig> configs) throws IOException {
        Map<String, ParserConfig> map = new LinkedHashMap<>();
        ParserConfig generic = null;
        if (configs != null) {
            for (ParserConfig config : configs) {
                if (config.isGeneric()) {
                    generic = config;
                } else {
                    map.put(config.getTargetPackage(), config);
                }
            }
        }
        if (generic == null) {
            try (InputStream input = ParserRegistry.class.getResourceAsStream("/parsers/generic-2026.1.json")) {
                if (input == null) {
                    throw new IOException("missing generic parser resource");
                }
                generic = ParserConfig.fromJson(input);
            }
        }
        return new ParserRegistry(map, generic);
    }

    public ParserConfig resolve(String packageName) {
        ParserConfig config = byPackage.get(packageName);
        return config == null ? generic : config;
    }

    public boolean hasSpecificConfig(String packageName) {
        return byPackage.containsKey(packageName);
    }

    public ParserRegistry withOverride(ParserConfig config) throws IOException {
        Map<String, ParserConfig> map = new LinkedHashMap<>(byPackage);
        ParserConfig nextGeneric = generic;
        if (config.isGeneric()) {
            nextGeneric = config;
        } else {
            map.put(config.getTargetPackage(), config);
        }
        return new ParserRegistry(map, nextGeneric);
    }

    public ParserConfig getGeneric() {
        return generic;
    }
}
