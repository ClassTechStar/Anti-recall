/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.store;

import com.qsboy.antirecall.core.model.MsgEnvelope;
import com.qsboy.antirecall.core.model.NormalizationEvent;
import com.qsboy.antirecall.core.recall.RecallCandidate;

/**
 * 存储抽象，App 层用 Room + SQLCipher 实现，core 单测用内存实现。
 */
public interface MessageStore {

    long insertMessage(MsgEnvelope message);

    void applyRecall(RecallCandidate recall);

    void recordEvent(NormalizationEvent event);
}
