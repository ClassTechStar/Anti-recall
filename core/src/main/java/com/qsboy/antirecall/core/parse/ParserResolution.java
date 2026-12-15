/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

/**
 * 一次解析的规则选择结果，显式区分「精确匹配」与「未知版本/通用规则回退」，
 * 供归一化阶段做置信度降档与事件记录（方案 §6/§9）。
 */
public final class ParserResolution {

    private final ParserConfig config;
    private final boolean specific;
    private final boolean versionMatched;

    public ParserResolution(ParserConfig config, boolean specific, boolean versionMatched) {
        this.config = config;
        this.specific = specific;
        this.versionMatched = versionMatched;
    }

    public ParserConfig getConfig() {
        return config;
    }

    public boolean isSpecific() {
        return specific;
    }

    public boolean isVersionMatched() {
        return versionMatched;
    }
}
