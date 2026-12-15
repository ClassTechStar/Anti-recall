/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.rules;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.qsboy.antirecall.core.util.Hashes;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.Signature;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 规则包签名工具（维护者离线签发/测试用，不参与 App 运行时流程）。
 */
public final class RulePackSigner {

    private RulePackSigner() {
    }

    public static KeyPair generateKeyPair() throws RulePackException {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance(RulePackKeys.ALGORITHM);
            return generator.generateKeyPair();
        } catch (Exception e) {
            throw new RulePackException("Ed25519 key pair generation failed", e);
        }
    }

    public static byte[] sign(int version, String payloadJson, PrivateKey privateKey,
                              String keyId, long issuedAt) throws RulePackException {
        if (privateKey == null) {
            throw new RulePackException("private key is required");
        }
        if (version <= 0) {
            throw new RulePackException("version must be positive");
        }
        byte[] payloadBytes = payloadJson.getBytes(StandardCharsets.UTF_8);
        String payloadBase64 = Base64.getEncoder().encodeToString(payloadBytes);
        String sha256 = Hashes.sha256Hex(payloadBytes);
        byte[] signature;
        try {
            Signature signer = Signature.getInstance(RulePackKeys.ALGORITHM);
            signer.initSign(privateKey);
            signer.update(RulePackVerifier.signingInput(version, payloadBase64));
            signature = signer.sign();
        } catch (Exception e) {
            throw new RulePackException("rule pack signing failed", e);
        }
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("format", RulePackVerifier.FORMAT);
        envelope.put("ver", version);
        envelope.put("keyId", keyId == null ? "" : keyId);
        envelope.put("issuedAt", issuedAt);
        envelope.put("sha256", sha256);
        envelope.put("payload", payloadBase64);
        envelope.put("sigAlg", RulePackKeys.ALGORITHM);
        envelope.put("sig", Base64.getEncoder().encodeToString(signature));
        Gson gson = new GsonBuilder().disableHtmlEscaping().create();
        return gson.toJson(envelope).getBytes(StandardCharsets.UTF_8);
    }
}
