/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core;

import com.qsboy.antirecall.core.model.ConversationType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.RawMessage;
import com.qsboy.antirecall.core.model.RawNotification;
import com.qsboy.antirecall.core.model.SenderRef;
import com.qsboy.antirecall.core.parse.ConversationKeys;
import com.qsboy.antirecall.core.parse.ParserRegistry;

import java.io.IOException;

public final class TestFixtures {

    public static final String WECHAT = "com.tencent.mm";
    public static final String QQ = "com.tencent.mobileqq";
    public static final long BASE_TIME = 1_700_000_000_000L;

    private TestFixtures() {
    }

    public static ParserRegistry registry() {
        try {
            return ParserRegistry.loadDefaults();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    public static RawNotification.Builder notification(String key, String title, String text, long postTime) {
        return RawNotification.builder()
                .packageName(WECHAT)
                .key(key)
                .title(title)
                .conversationTitle(title)
                .text(text)
                .postTime(postTime)
                .category("msg");
    }

    public static RawMessage message(String sender, String text, long time) {
        return new RawMessage(text, sender, time, null, null);
    }

    public static MsgEnvelope envelope(String packageName, String conversationTitle, String senderName,
                                       boolean self, String text, long timestamp) {
        String conversationKey = ConversationKeys.of(packageName, conversationTitle);
        String senderKey = ConversationKeys.senderKey(packageName, conversationKey, senderName);
        return MsgEnvelope.builder()
                .packageName(packageName)
                .notificationKey("key-" + conversationKey)
                .conversationKey(conversationKey)
                .conversationTitle(conversationTitle)
                .conversationType(ConversationType.PRIVATE)
                .sender(SenderRef.of(senderKey, senderName, null, self))
                .kind(MessageKind.TEXT)
                .text(text)
                .timestamp(timestamp)
                .capturedAt(timestamp + 1)
                .parserVersion("test")
                .build();
    }
}
