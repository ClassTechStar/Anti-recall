/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.rules;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonSyntaxException;
import com.qsboy.antirecall.core.parse.ParserConfig;
import com.qsboy.antirecall.core.util.Hashes;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.PublicKey;
import java.security.Signature;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

/**
 * 规则包验签与 Schema 校验（方案 §8/§10）。
 *
 * <p>信封格式（JSON）：
 * <pre>{@code
 * {
 *   "format": "anti-recall-rules/1",
 *   "ver": 12,
 *   "payload": "<base64(utf8(payloadJson))>",
 *   "sha256": "<hex>",
 *   "sigAlg": "Ed25519",
 *   "keyId": "...",
 *   "issuedAt": 1760000000000,
 *   "sig": "<base64(Ed25519(format\nver\npayloadBase64))>"
 * }
 * }</pre>
 * payloadJson 可为单个解析规则对象、规则数组，或 {"configs":[...]}。
 */
public final class RulePackVerifier {

    public static final String FORMAT = "anti-recall-rules/1";
    private static final String SIG_ALG = "Ed25519";

    private RulePackVerifier() {
    }

    public static RulePack verify(byte[] envelopeBytes, PublicKey publicKey)
            throws RulePackException {
        if (envelopeBytes == null || envelopeBytes.length == 0) {
            throw new RulePackException("empty rule pack");
        }
        if (publicKey == null) {
            throw new RulePackException("public key is required");
        }
        String envelopeText = new String(envelopeBytes, StandardCharsets.UTF_8);
        JsonObject envelope;
        try {
            JsonElement parsed = JsonParser.parseString(envelopeText);
            if (parsed == null || !parsed.isJsonObject()) {
                throw new RulePackException("rule pack envelope must be a JSON object");
            }
            envelope = parsed.getAsJsonObject();
        } catch (JsonSyntaxException e) {
            throw new RulePackException("invalid rule pack JSON", e);
        }

        String format = stringField(envelope, "format");
        if (!FORMAT.equals(format)) {
            throw new RulePackException("unsupported rule pack format: " + format);
        }
        int version = intField(envelope, "ver");
        if (version <= 0) {
            throw new RulePackException("rule pack ver must be positive");
        }
        String sigAlg = stringField(envelope, "sigAlg");
        if (sigAlg != null && !sigAlg.isEmpty() && !SIG_ALG.equalsIgnoreCase(sigAlg)) {
            throw new RulePackException("unsupported signature algorithm: " + sigAlg);
        }
        String payloadBase64 = stringField(envelope, "payload");
        String expectedSha256 = stringField(envelope, "sha256");
        String signatureBase64 = stringField(envelope, "sig");
        if (payloadBase64 == null || payloadBase64.isEmpty()
                || expectedSha256 == null || expectedSha256.isEmpty()
                || signatureBase64 == null || signatureBase64.isEmpty()) {
            throw new RulePackException("rule pack missing payload/sha256/sig");
        }

        byte[] payloadBytes;
        byte[] signatureBytes;
        try {
            payloadBytes = Base64.getDecoder().decode(payloadBase64);
            signatureBytes = Base64.getDecoder().decode(signatureBase64);
        } catch (IllegalArgumentException e) {
            throw new RulePackException("invalid base64 in rule pack", e);
        }

        String actualSha256 = Hashes.sha256Hex(payloadBytes);
        if (!MessageDigest.isEqual(actualSha256.getBytes(StandardCharsets.UTF_8),
                expectedSha256.toLowerCase(java.util.Locale.ROOT).getBytes(StandardCharsets.UTF_8))) {
            throw new RulePackException("rule pack sha256 mismatch");
        }

        byte[] signingInput = signingInput(version, payloadBase64);
        boolean verified;
        try {
            Signature verifier = Signature.getInstance(SIG_ALG);
            verifier.initVerify(publicKey);
            verifier.update(signingInput);
            verified = verifier.verify(signatureBytes);
        } catch (Exception e) {
            throw new RulePackException("signature verification failed to run", e);
        }
        if (!verified) {
            throw new RulePackException("rule pack signature invalid");
        }

        String payloadJson = new String(payloadBytes, StandardCharsets.UTF_8);
        List<ParserConfig> configs = parseConfigs(payloadJson);
        if (configs.isEmpty()) {
            throw new RulePackException("rule pack contains no parser config");
        }
        return new RulePack(format, version, stringField(envelope, "keyId"),
                longField(envelope, "issuedAt"), actualSha256, payloadJson, configs);
    }

    static byte[] signingInput(int version, String payloadBase64) {
        return (FORMAT + "\n" + version + "\n" + payloadBase64).getBytes(StandardCharsets.UTF_8);
    }

    /**
     * 解析已持久化的规则载荷 JSON（不验签；仅用于已通过验签后写入数据库的载荷）。
     */
    public static List<ParserConfig> parsePayload(String payloadJson) throws RulePackException {
        return parseConfigs(payloadJson);
    }

    private static List<ParserConfig> parseConfigs(String payloadJson) throws RulePackException {
        List<ParserConfig> configs = new ArrayList<>();
        try {
            JsonElement root = JsonParser.parseString(payloadJson);
            if (root == null) {
                throw new RulePackException("empty rule pack payload");
            }
            if (root.isJsonArray()) {
                JsonArray array = root.getAsJsonArray();
                for (JsonElement element : array) {
                    configs.add(parseConfig(element));
                }
            } else if (root.isJsonObject() && root.getAsJsonObject().has("configs")) {
                JsonElement list = root.getAsJsonObject().get("configs");
                if (list == null || !list.isJsonArray()) {
                    throw new RulePackException("payload configs must be an array");
                }
                for (JsonElement element : list.getAsJsonArray()) {
                    configs.add(parseConfig(element));
                }
            } else {
                configs.add(parseConfig(root));
            }
        } catch (JsonSyntaxException e) {
            throw new RulePackException("invalid rule payload JSON", e);
        }
        return configs;
    }

    private static ParserConfig parseConfig(JsonElement element) throws RulePackException {
        if (element == null || !element.isJsonObject()) {
            throw new RulePackException("parser config must be a JSON object");
        }
        try {
            return ParserConfig.fromJson(new StringReader(element.toString()));
        } catch (IOException | IllegalArgumentException e) {
            throw new RulePackException("invalid parser config: " + e.getMessage(), e);
        }
    }

    private static String stringField(JsonObject object, String name) {
        if (!object.has(name) || object.get(name).isJsonNull()) {
            return null;
        }
        return object.get(name).getAsString();
    }

    private static int intField(JsonObject object, String name) throws RulePackException {
        if (!object.has(name) || object.get(name).isJsonNull()) {
            throw new RulePackException("rule pack missing " + name);
        }
        try {
            return object.get(name).getAsInt();
        } catch (RuntimeException e) {
            throw new RulePackException("rule pack field " + name + " must be an integer", e);
        }
    }

    private static long longField(JsonObject object, String name) {
        if (!object.has(name) || object.get(name).isJsonNull()) {
            return 0L;
        }
        try {
            return object.get(name).getAsLong();
        } catch (RuntimeException e) {
            return 0L;
        }
    }
}
