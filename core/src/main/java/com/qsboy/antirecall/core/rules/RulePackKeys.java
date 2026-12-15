/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.rules;

import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Base64;

/**
 * Ed25519 公钥/私钥编解码（方案 §8 规则包签名）。
 * 默认公钥为 2026 基线占位公钥；发布前替换为维护者离线持有的私钥所对应的公钥，
 * 私钥不进入仓库与 APK。
 */
public final class RulePackKeys {

    public static final String ALGORITHM = "Ed25519";

    /**
     * 2026 基线占位公钥（Base64 X.509）。对应私钥不在仓库中，正式发布前替换。
     */
    public static final String DEFAULT_PUBLIC_KEY_BASE64 =
            "MCowBQYDK2VwAyEA7tuosFwGuHYTL1eNC/7CyHLdPtWo6K+HBUzJAuPIFMc=";

    private RulePackKeys() {
    }

    public static PublicKey publicKey(String base64) throws RulePackException {
        if (base64 == null || base64.trim().isEmpty()) {
            throw new RulePackException("public key is empty");
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(base64.trim());
            return KeyFactory.getInstance(ALGORITHM).generatePublic(new X509EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new RulePackException("invalid public key", e);
        }
    }

    public static PrivateKey privateKey(String base64) throws RulePackException {
        if (base64 == null || base64.trim().isEmpty()) {
            throw new RulePackException("private key is empty");
        }
        try {
            byte[] bytes = Base64.getDecoder().decode(base64.trim());
            return KeyFactory.getInstance(ALGORITHM).generatePrivate(new PKCS8EncodedKeySpec(bytes));
        } catch (Exception e) {
            throw new RulePackException("invalid private key", e);
        }
    }

    public static String encode(PublicKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }

    public static String encode(PrivateKey key) {
        return Base64.getEncoder().encodeToString(key.getEncoded());
    }
}
