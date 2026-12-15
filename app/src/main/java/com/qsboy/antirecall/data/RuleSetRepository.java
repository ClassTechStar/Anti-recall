/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.util.Log;

import com.qsboy.antirecall.core.parse.ParserConfig;
import com.qsboy.antirecall.core.parse.ParserRegistry;
import com.qsboy.antirecall.core.rules.RulePack;
import com.qsboy.antirecall.core.rules.RulePackException;
import com.qsboy.antirecall.core.rules.RulePackKeys;
import com.qsboy.antirecall.core.rules.RulePackVerifier;
import com.qsboy.antirecall.core.util.Hashes;
import com.qsboy.antirecall.data.dao.RuleSetDao;
import com.qsboy.antirecall.data.entity.RuleSetEntity;

import java.security.PublicKey;
import java.util.Collections;
import java.util.List;

/**
 * 规则包仓库（方案 §5.2/§8/§10）：内置规则 + 签名导入规则，带回滚指针。
 * 零外联约束下当前仅支持本地签名规则包导入；远端拉取接口未接线（见待确认清单）。
 */
public final class RuleSetRepository {

    private static final String TAG = "RuleSet";
    public static final String SOURCE_BUILTIN = "BUILTIN";
    public static final String SOURCE_REMOTE = "REMOTE";
    public static final String BUILTIN_VER = "builtin-2026.1";

    private final RuleSetDao dao;

    public RuleSetRepository(AppDatabase database) {
        this.dao = database.ruleSetDao();
    }

    /**
     * 保证至少有一个生效规则集；首次启动写入内置规则记录。
     */
    public synchronized RuleSetEntity ensureBuiltin() {
        RuleSetEntity active = dao.active();
        if (active != null) {
            return active;
        }
        RuleSetEntity builtin = dao.findByVer(BUILTIN_VER);
        if (builtin == null) {
            builtin = new RuleSetEntity();
            builtin.ver = BUILTIN_VER;
            builtin.source = SOURCE_BUILTIN;
            builtin.sha256 = builtinSha256();
            builtin.appliedAt = System.currentTimeMillis();
            builtin.active = false;
            builtin.payload = "";
            builtin.rollbackTo = null;
            builtin.issuedAt = 0L;
            builtin.keyId = null;
            dao.upsert(builtin);
        }
        dao.deactivateAll();
        dao.activate(BUILTIN_VER);
        return dao.findByVer(BUILTIN_VER);
    }

    /**
     * 当前生效的远程规则配置；内置规则或解析失败时返回空列表（调用方使用内置配置）。
     */
    public List<ParserConfig> activeConfigs() {
        RuleSetEntity active = ensureBuiltin();
        if (active == null || !SOURCE_REMOTE.equals(active.source)
                || active.payload == null || active.payload.isEmpty()) {
            return Collections.emptyList();
        }
        try {
            return RulePackVerifier.parsePayload(active.payload);
        } catch (RulePackException e) {
            Log.w(TAG, "active rule payload invalid, fallback to builtin: " + e.getMessage());
            dao.deactivateAll();
            dao.activate(BUILTIN_VER);
            return Collections.emptyList();
        }
    }

    /**
     * 使用内置公钥校验并导入签名规则包。
     */
    public RulePack importSignedPack(byte[] envelope) throws RulePackException {
        PublicKey key;
        try {
            key = RulePackKeys.publicKey(RulePackKeys.DEFAULT_PUBLIC_KEY_BASE64);
        } catch (RulePackException e) {
            throw new RulePackException("builtin public key unavailable", e);
        }
        return importSignedPack(envelope, key);
    }

    /**
     * 校验并导入签名规则包：要求版本号高于已导入的最大远端版本，写入回滚指针。
     */
    public synchronized RulePack importSignedPack(byte[] envelope, PublicKey publicKey)
            throws RulePackException {
        RulePack pack = RulePackVerifier.verify(envelope, publicKey);
        RuleSetEntity active = ensureBuiltin();
        RuleSetEntity latestRemote = dao.latestRemote();
        if (latestRemote != null) {
            int latestVersion = parseVersion(latestRemote.ver);
            if (pack.getVersion() <= latestVersion) {
                throw new RulePackException("rule pack version must be greater than "
                        + latestRemote.ver);
            }
        }
        RuleSetEntity entity = new RuleSetEntity();
        entity.ver = pack.getVersionString();
        entity.source = SOURCE_REMOTE;
        entity.sha256 = pack.getSha256();
        entity.appliedAt = System.currentTimeMillis();
        entity.active = true;
        entity.payload = pack.getPayloadJson();
        entity.rollbackTo = active == null ? BUILTIN_VER : active.ver;
        entity.issuedAt = pack.getIssuedAt();
        entity.keyId = pack.getKeyId();
        dao.deactivateAll();
        dao.upsert(entity);
        return pack;
    }

    /**
     * 回滚到上一生效版本（遵循 ruleset.rollbackTo 指针）；无可用目标返回 null。
     */
    public synchronized String rollback() {
        RuleSetEntity active = dao.active();
        if (active == null) {
            return null;
        }
        RuleSetEntity target = null;
        if (active.rollbackTo != null && !active.rollbackTo.isEmpty()) {
            target = dao.findByVer(active.rollbackTo);
        }
        if (target == null || target.ver.equals(active.ver)) {
            for (RuleSetEntity entity : dao.all()) {
                if (!entity.ver.equals(active.ver)) {
                    target = entity;
                    break;
                }
            }
        }
        if (target == null || target.ver.equals(active.ver)) {
            return null;
        }
        dao.deactivateAll();
        dao.activate(target.ver);
        return target.ver;
    }

    public List<RuleSetEntity> all() {
        return dao.all();
    }

    public RuleSetEntity active() {
        return dao.active();
    }

    public void reset() {
        dao.deleteAll();
    }

    private static int parseVersion(String ver) {
        try {
            return Integer.parseInt(ver);
        } catch (Exception e) {
            return 0;
        }
    }

    private static String builtinSha256() {
        try {
            ParserRegistry registry = ParserRegistry.loadDefaults();
            StringBuilder builder = new StringBuilder();
            for (ParserConfig config : registry.getAll()) {
                builder.append(config.getId()).append('|')
                        .append(config.getVersion()).append('|')
                        .append(config.getTargetPackage()).append('\n');
            }
            return Hashes.sha256Hex(builder.toString());
        } catch (Exception e) {
            return Hashes.sha256Hex(BUILTIN_VER);
        }
    }
}
