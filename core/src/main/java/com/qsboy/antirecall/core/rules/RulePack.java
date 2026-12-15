/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.rules;

import com.qsboy.antirecall.core.parse.ParserConfig;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 验签通过后的规则包（方案 §8/§10）。规则包只描述字段/正则，不能执行代码。
 */
public final class RulePack {

    private final String format;
    private final int version;
    private final String keyId;
    private final long issuedAt;
    private final String sha256;
    private final String payloadJson;
    private final List<ParserConfig> configs;

    public RulePack(String format, int version, String keyId, long issuedAt,
                    String sha256, String payloadJson, List<ParserConfig> configs) {
        this.format = format;
        this.version = version;
        this.keyId = keyId;
        this.issuedAt = issuedAt;
        this.sha256 = sha256;
        this.payloadJson = payloadJson;
        this.configs = Collections.unmodifiableList(new ArrayList<>(configs));
    }

    public String getFormat() {
        return format;
    }

    public int getVersion() {
        return version;
    }

    public String getVersionString() {
        return String.valueOf(version);
    }

    public String getKeyId() {
        return keyId;
    }

    public long getIssuedAt() {
        return issuedAt;
    }

    public String getSha256() {
        return sha256;
    }

    /**
     * 已解码的载荷 JSON（用于持久化，回滚时无需重新下载）。
     */
    public String getPayloadJson() {
        return payloadJson;
    }

    public List<ParserConfig> getConfigs() {
        return configs;
    }
}
