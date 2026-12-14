/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.parse;

import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;

import java.util.Collections;
import java.util.List;

public final class NormalizationResult {

    private static final NormalizationResult EMPTY =
            new NormalizationResult(Collections.emptyList(), Collections.emptyList(),
                    false, false, false, false);

    private final List<MsgEnvelope> messages;
    private final List<NormalizationEvent> events;
    private final boolean groupSummaryIgnored;
    private final boolean categoryIgnored;
    private final boolean recallNotice;
    private final boolean parserFallback;

    public NormalizationResult(List<MsgEnvelope> messages, List<NormalizationEvent> events,
                               boolean groupSummaryIgnored, boolean categoryIgnored,
                               boolean recallNotice, boolean parserFallback) {
        this.messages = Collections.unmodifiableList(messages);
        this.events = Collections.unmodifiableList(events);
        this.groupSummaryIgnored = groupSummaryIgnored;
        this.categoryIgnored = categoryIgnored;
        this.recallNotice = recallNotice;
        this.parserFallback = parserFallback;
    }

    public static NormalizationResult empty() {
        return EMPTY;
    }

    public List<MsgEnvelope> getMessages() {
        return messages;
    }

    public List<NormalizationEvent> getEvents() {
        return events;
    }

    public boolean isGroupSummaryIgnored() {
        return groupSummaryIgnored;
    }

    public boolean isCategoryIgnored() {
        return categoryIgnored;
    }

    public boolean isRecallNotice() {
        return recallNotice;
    }

    public boolean isParserFallback() {
        return parserFallback;
    }
}
