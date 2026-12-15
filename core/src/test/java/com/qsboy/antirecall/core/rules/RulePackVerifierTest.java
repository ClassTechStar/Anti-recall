/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.rules;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.KeyPair;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RulePackVerifierTest {

    private static KeyPair keyPair;
    private static KeyPair otherPair;

    private static final String PAYLOAD = "[{"
            + "\"ver\":12,\"pkg\":\"com.tencent.mm\",\"appVer\":\"8.0.*\","
            + "\"displayName\":\"微信\","
            + "\"senderSplit\":{\"sep\":[\":\",\"：\"],\"digitGuard\":true,"
            + "\"stripPrefix\":\"^\\\\[\\\\d+(条)?\\\\]\\\\s*\"},"
            + "\"groupRule\":{\"titleHints\":[\"群\",\"Group\"],\"senderNeTitle\":true},"
            + "\"recallText\":\"^(.{1,40})撤回了一条消息$\","
            + "\"kinds\":{\"redPacket\":\"\\\\[红包\\\\]\",\"image\":\"\\\\[图片\\\\]\"}"
            + "}]";

    @BeforeAll
    static void setUp() throws Exception {
        keyPair = RulePackSigner.generateKeyPair();
        otherPair = RulePackSigner.generateKeyPair();
    }

    @Test
    void verifiesSignedRulePackAndParsesConfigs() throws Exception {
        byte[] envelope = RulePackSigner.sign(12, PAYLOAD, keyPair.getPrivate(), "test", 1_760_000_000_000L);

        RulePack pack = RulePackVerifier.verify(envelope, keyPair.getPublic());

        assertEquals(12, pack.getVersion());
        assertEquals("12", pack.getVersionString());
        assertEquals(1, pack.getConfigs().size());
        assertEquals("com.tencent.mm", pack.getConfigs().get(0).getTargetPackage());
        assertEquals("8.0.*", pack.getConfigs().get(0).getAppVerPattern());
        assertEquals(64, pack.getSha256().length());
        assertEquals(PAYLOAD, pack.getPayloadJson());
        assertTrue(pack.getConfigs().get(0).isRecallText("张三撤回了一条消息"));
    }

    @Test
    void rejectsTamperedPayload() throws Exception {
        byte[] envelope = RulePackSigner.sign(12, PAYLOAD, keyPair.getPrivate(), "test", 1L);
        String text = new String(envelope, StandardCharsets.UTF_8);
        String tampered = text.replace("\"ver\":12", "\"ver\":13");

        RulePackException error = assertThrows(RulePackException.class,
                () -> RulePackVerifier.verify(tampered.getBytes(StandardCharsets.UTF_8),
                        keyPair.getPublic()));
        assertTrue(error.getMessage().contains("signature") || error.getMessage().contains("sha256"));
    }

    @Test
    void rejectsWrongKey() throws Exception {
        byte[] envelope = RulePackSigner.sign(12, PAYLOAD, keyPair.getPrivate(), "test", 1L);
        assertThrows(RulePackException.class,
                () -> RulePackVerifier.verify(envelope, otherPair.getPublic()));
    }

    @Test
    void rejectsBadFormatAndVersion() throws Exception {
        byte[] envelope = RulePackSigner.sign(12, PAYLOAD, keyPair.getPrivate(), "test", 1L);
        String wrongFormat = new String(envelope, StandardCharsets.UTF_8)
                .replace("anti-recall-rules/1", "anti-recall-rules/2");
        assertThrows(RulePackException.class,
                () -> RulePackVerifier.verify(wrongFormat.getBytes(StandardCharsets.UTF_8),
                        keyPair.getPublic()));
        assertThrows(RulePackException.class,
                () -> RulePackSigner.sign(0, PAYLOAD, keyPair.getPrivate(), "test", 1L));
    }

    @Test
    void rejectsInvalidConfigInsidePayload() throws Exception {
        String invalidPayload = "{\"ver\":1,\"pkg\":\"x\",\"kinds\":{\"unknownKind\":\"a\"}}";
        byte[] envelope = RulePackSigner.sign(1, invalidPayload, keyPair.getPrivate(), "test", 1L);
        // 未知 kinds key 会被忽略但 pkg 合法；构造真正非法正则验证 Schema 校验。
        String badRegex = "{\"ver\":1,\"pkg\":\"x\",\"recallText\":\"(\"}";
        byte[] badEnvelope = RulePackSigner.sign(1, badRegex, keyPair.getPrivate(), "test", 1L);
        assertThrows(RulePackException.class,
                () -> RulePackVerifier.verify(badEnvelope, keyPair.getPublic()));
        RulePack pack = RulePackVerifier.verify(envelope, keyPair.getPublic());
        assertEquals(1, pack.getConfigs().size());
    }

    @Test
    void parsesSingleObjectAndConfigsWrapper() throws Exception {
        String single = ParserRuleJson.SINGLE;
        byte[] objectEnvelope = RulePackSigner.sign(3, single, keyPair.getPrivate(), "k", 1L);
        assertEquals(1, RulePackVerifier.verify(objectEnvelope, keyPair.getPublic()).getConfigs().size());

        String wrapped = "{\"configs\":" + PAYLOAD + "}";
        byte[] wrappedEnvelope = RulePackSigner.sign(4, wrapped, keyPair.getPrivate(), "k", 1L);
        assertEquals(1, RulePackVerifier.verify(wrappedEnvelope, keyPair.getPublic()).getConfigs().size());
    }

    private static final class ParserRuleJson {
        private static final String SINGLE = "{\"ver\":2,\"pkg\":\"com.tencent.mobileqq\","
                + "\"displayName\":\"QQ\",\"recallText\":\"^(.{1,40})撤回了一条消息$\"}";
    }
}
