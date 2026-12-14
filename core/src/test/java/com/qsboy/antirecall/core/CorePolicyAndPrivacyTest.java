/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core;

import com.qsboy.antirecall.core.filter.CaptureFilterPolicy;
import com.qsboy.antirecall.core.filter.FilterDecision;
import com.qsboy.antirecall.core.filter.FilterSettings;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.parse.ConversationKeys;
import com.qsboy.antirecall.core.privacy.LogRedactor;
import com.qsboy.antirecall.core.recall.RecallTextParser;
import com.qsboy.antirecall.core.parse.ParserRegistry;
import org.junit.jupiter.api.Test;

import static com.qsboy.antirecall.core.TestFixtures.BASE_TIME;
import static com.qsboy.antirecall.core.TestFixtures.WECHAT;
import static com.qsboy.antirecall.core.TestFixtures.envelope;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CorePolicyAndPrivacyTest {

    @Test
    void filterDropsSelfBlacklistedAndSystemMessages() {
        MsgEnvelope self = envelope(WECHAT, "张三", "我", true, "hi", BASE_TIME);
        CaptureFilterPolicy ignoreSelf = new CaptureFilterPolicy(
                FilterSettings.builder().ignoreSelf(true).build());
        assertFalse(ignoreSelf.evaluate(self).isStore());
        assertEquals("self_message", ignoreSelf.evaluate(self).getReason());

        MsgEnvelope other = envelope(WECHAT, "张三", "张三", false, "hi", BASE_TIME);
        CaptureFilterPolicy blacklistConversation = new CaptureFilterPolicy(
                FilterSettings.builder()
                        .addIgnoredConversation(ConversationKeys.of(WECHAT, "张三"))
                        .build());
        assertFalse(blacklistConversation.evaluate(other).isStore());

        CaptureFilterPolicy blacklistSender = new CaptureFilterPolicy(
                FilterSettings.builder()
                        .addIgnoredSender(other.getSender().getKey())
                        .build());
        assertFalse(blacklistSender.evaluate(other).isStore());

        MsgEnvelope system = MsgEnvelope.builder()
                .packageName(WECHAT)
                .conversationKey(other.getConversationKey())
                .conversationTitle("家庭群")
                .sender(other.getSender())
                .kind(MessageKind.SYSTEM)
                .text("张三加入了群聊")
                .timestamp(BASE_TIME)
                .build();
        assertFalse(new CaptureFilterPolicy(FilterSettings.defaults()).evaluate(system).isStore());

        FilterDecision keep = new CaptureFilterPolicy(FilterSettings.defaults()).evaluate(other);
        assertTrue(keep.isStore());
    }

    @Test
    void redactedLogsNeverContainMessageBody() {
        String secret = "银行卡密码是 123456";
        String description = LogRedactor.describe(secret);

        assertFalse(description.contains(secret));
        assertFalse(description.contains("银行卡"));
        assertTrue(description.startsWith("len="));
        assertEquals("null", LogRedactor.describe(null));
    }

    @Test
    void recallTextParserHandlesQuotesAndEnglish() {
        ParserRegistry registry = TestFixtures.registry();
        assertNotNull(RecallTextParser.parse(registry.resolve(WECHAT), "\"张三\" 撤回了一条消息"));
        assertEquals("张三", RecallTextParser.parse(registry.resolve(WECHAT), "张三撤回了一条消息").getRecallerName());
        assertTrue(RecallTextParser.parse(registry.resolve(WECHAT), "你撤回了一条消息").isSelf());
        assertNotNull(RecallTextParser.parse(registry.resolve(WECHAT), "Zhang recalled a message."));
        assertEquals(null, RecallTextParser.parse(registry.resolve(WECHAT), "今天天气不错"));
    }
}
