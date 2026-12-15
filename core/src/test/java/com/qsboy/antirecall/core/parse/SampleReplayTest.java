/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import com.qsboy.antirecall.core.model.EventType;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;
import com.qsboy.antirecall.core.model.RawMessage;
import com.qsboy.antirecall.core.model.RawNotification;

import org.junit.jupiter.api.Test;

import java.io.InputStreamReader;
import java.io.Reader;
import java.lang.reflect.Type;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 样本库回放测试（方案 §10）：每个目标 App 版本 ≥30 条通知样本，覆盖私聊/群聊/折叠/详情关闭/
 * 撤回/红包/转账/图片/视频/语音/文件/链接/名片/多行/时间守卫/英文撤回等场景。
 */
class SampleReplayTest {

    private static final String[] FILES = {
            "/samples/wechat-2026.1.json",
            "/samples/qq-2026.1.json"
    };
    private static final long BASE_TIME = 1_700_000_000_000L;

    private final ParserRegistry registry = load();

    @Test
    void replaysWechatSamples() throws Exception {
        replay("/samples/wechat-2026.1.json");
    }

    @Test
    void replaysQqSamples() throws Exception {
        replay("/samples/qq-2026.1.json");
    }

    @Test
    void eachTargetVersionHasAtLeastThirtySamples() throws Exception {
        for (String file : FILES) {
            assertTrue(loadCases(file).size() >= 30, file + " should have at least 30 samples");
        }
    }

    private void replay(String file) throws Exception {
        NotificationNormalizer normalizer = new NotificationNormalizer(registry, () -> BASE_TIME);
        for (Sample sample : loadCases(file)) {
            NormalizationResult result = normalizer.normalize(toRaw(sample));
            String context = file + "#" + sample.name;
            if (sample.expectCount >= 0) {
                assertEquals(sample.expectCount, result.getMessages().size(), context + " count");
            }
            if (sample.expectRecall != null) {
                assertEquals(sample.expectRecall.booleanValue(), result.isRecallNotice(),
                        context + " recall");
            }
            if (sample.expectEvent != null) {
                boolean found = false;
                for (NormalizationEvent event : result.getEvents()) {
                    if (event.getType() == EventType.valueOf(sample.expectEvent)) {
                        found = true;
                        break;
                    }
                }
                assertTrue(found, context + " expected event " + sample.expectEvent);
            }
            if (sample.expectCount <= 0) {
                continue;
            }
            MsgEnvelope first = result.getMessages().get(0);
            if (sample.expectSender != null) {
                assertEquals(sample.expectSender, first.getSender().getName(), context + " sender");
            }
            if (sample.expectText != null) {
                assertEquals(sample.expectText, first.getText(), context + " text");
            }
            if (sample.expectConv != null) {
                assertEquals(sample.expectConv, first.getConversationType().name(),
                        context + " convType");
            }
            if (sample.expectKind != null) {
                assertEquals(MessageKind.valueOf(sample.expectKind), first.getKind(),
                        context + " kind");
            }
            if (sample.expectTimestamp > 0) {
                assertEquals(sample.expectTimestamp, first.getTimestamp(),
                        context + " timestamp");
            }
        }
    }

    private static RawNotification toRaw(Sample sample) {
        RawNotification.Builder builder = RawNotification.builder()
                .packageName(sample.pkg)
                .key("sample-" + sample.name)
                .title(sample.title)
                .conversationTitle(sample.title)
                .text(sample.text)
                .bigText(sample.bigText)
                .category(sample.category == null ? "msg" : sample.category)
                .groupSummary(Boolean.TRUE.equals(sample.groupSummary))
                .groupConversation(Boolean.TRUE.equals(sample.groupConv))
                .postTime(sample.postTime > 0 ? sample.postTime : BASE_TIME)
                .targetAppVersion(sample.appVer);
        if (sample.messages != null) {
            for (SampleMessage message : sample.messages) {
                builder.addMessage(new RawMessage(message.text, message.sender,
                        message.time, message.dataUri, message.mime));
            }
        }
        return builder.build();
    }

    private static List<Sample> loadCases(String file) throws Exception {
        Type type = new TypeToken<List<Sample>>() {
        }.getType();
        try (Reader reader = new InputStreamReader(
                SampleReplayTest.class.getResourceAsStream(file), StandardCharsets.UTF_8)) {
            List<Sample> cases = new Gson().fromJson(reader, type);
            assertNotNull(cases, file);
            return cases;
        }
    }

    private static ParserRegistry load() {
        try {
            return ParserRegistry.loadDefaults();
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    private static final class Sample {
        String name;
        String pkg;
        String appVer;
        String title;
        String text;
        String bigText;
        String category;
        Boolean groupSummary;
        Boolean groupConv;
        Boolean expectRecall;
        String expectEvent;
        String expectSender;
        String expectText;
        String expectConv;
        String expectKind;
        int expectCount = -1;
        long expectTimestamp;
        long postTime;
        List<SampleMessage> messages;
    }

    private static final class SampleMessage {
        String sender;
        String text;
        long time;
        String dataUri;
        String mime;
    }
}
