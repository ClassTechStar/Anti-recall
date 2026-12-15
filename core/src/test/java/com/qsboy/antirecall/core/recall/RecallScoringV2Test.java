/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.recall;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class RecallScoringV2Test {

    @Test
    void computesWeightedScoreWithSenderAndTimeFactors() {
        List<RecallSignalType> updated = Collections.singletonList(RecallSignalType.NOTIFICATION_UPDATED);
        assertEquals(0.6f, RecallScorer.score(updated, true, true), 0.001f);
        assertEquals(0.42f, RecallScorer.score(updated, false, true), 0.001f);
        assertEquals(0.48f, RecallScorer.score(updated, true, false), 0.001f);

        List<RecallSignalType> combined = Arrays.asList(
                RecallSignalType.NOTIFICATION_UPDATED, RecallSignalType.NOTIFICATION_REMOVED);
        assertEquals(0.9f, RecallScorer.score(combined, true, true), 0.001f);
        assertEquals(0.63f, RecallScorer.score(combined, false, true), 0.001f);
        assertEquals(1.0f, RecallScorer.score(Arrays.asList(
                RecallSignalType.NOTIFICATION_UPDATED,
                RecallSignalType.NOTIFICATION_REMOVED,
                RecallSignalType.ACCESSIBILITY_TEXT), true, true), 0.001f);
        assertEquals(0f, RecallScorer.score(Collections.emptyList(), true, true), 0.001f);
    }

    @Test
    void mapsScoreToStatus() {
        assertEquals(RecallStatus.RECALLED, RecallScorer.status(0.8f, 0.8f, 0.5f));
        assertEquals(RecallStatus.SUSPECTED, RecallScorer.status(0.6f, 0.8f, 0.5f));
        assertEquals(RecallStatus.WEAK, RecallScorer.status(0.48f, 0.8f, 0.5f));
        assertEquals(RecallStatus.SUSPECTED, RecallScorer.status(0.9f, 0.95f, 0.5f));
    }

    @Test
    void exposesSignalWeightsAndPrimaryReason() {
        assertEquals(0.6f, RecallSignalType.NOTIFICATION_UPDATED.getWeight(), 0.0001f);
        assertEquals(0.3f, RecallSignalType.NOTIFICATION_REMOVED.getWeight(), 0.0001f);
        assertEquals(0.6f, RecallSignalType.ACCESSIBILITY_TEXT.getWeight(), 0.0001f);
        assertEquals(0.6f, RecallSignalType.SYNC_TEXT.getWeight(), 0.0001f);

        assertEquals(RecallReason.ACCESSIBILITY_TEXT, RecallScorer.primaryReason(Arrays.asList(
                RecallSignalType.NOTIFICATION_REMOVED, RecallSignalType.ACCESSIBILITY_TEXT)));
        assertEquals(RecallReason.SYNC_TEXT, RecallScorer.primaryReason(
                Collections.singletonList(RecallSignalType.SYNC_TEXT)));
        assertEquals(RecallReason.NOTIFICATION_REMOVED, RecallScorer.primaryReason(
                Collections.singletonList(RecallSignalType.NOTIFICATION_REMOVED)));
    }

    @Test
    void adaptiveThresholdRaisesByFivePointsOverTwoPercent() {
        assertEquals(0.8f, AdaptiveRecallThreshold.nextThreshold(0.8f, 10, 5), 0.0001f);
        assertEquals(0.8f, AdaptiveRecallThreshold.nextThreshold(0.8f, 100, 2), 0.0001f);
        assertEquals(0.85f, AdaptiveRecallThreshold.nextThreshold(0.8f, 50, 2), 0.0001f);
        assertEquals(0.9f, AdaptiveRecallThreshold.nextThreshold(0.85f, 50, 5), 0.0001f);
        assertEquals(0.95f, AdaptiveRecallThreshold.nextThreshold(0.95f, 50, 5), 0.0001f);
        assertEquals(0.8f, AdaptiveRecallThreshold.clamp(0.5f), 0.0001f);
    }
}
