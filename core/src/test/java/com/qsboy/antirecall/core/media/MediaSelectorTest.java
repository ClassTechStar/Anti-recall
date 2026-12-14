/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.media;

import com.qsboy.antirecall.core.model.MessageKind;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaSelectorTest {

    private static final long NOW = 1_700_000_000_000L;

    @Test
    void picksClosestFileWithinWindow() {
        MediaFileInfo far = new MediaFileInfo("/a/far.jpg", "far.jpg", 1000, NOW - 4_000);
        MediaFileInfo close = new MediaFileInfo("/a/close.jpg", "close.jpg", 1000, NOW + 1_000);

        MediaFileInfo selected = MediaSelector.selectForKind(
                Arrays.asList(far, close), NOW, MessageKind.IMAGE);

        assertNotNull(selected);
        assertEquals("close.jpg", selected.getName());
    }

    @Test
    void rejectsFilesOutsideWindow() {
        MediaFileInfo old = new MediaFileInfo("/a/old.jpg", "old.jpg", 1000, NOW - 30_000);
        assertNull(MediaSelector.selectForKind(Collections.singletonList(old), NOW, MessageKind.IMAGE));
    }

    @Test
    void respectsExtensionWhitelist() {
        MediaFileInfo wrong = new MediaFileInfo("/a/wrong.mp4", "wrong.mp4", 1000, NOW);
        assertNull(MediaSelector.selectForKind(Collections.singletonList(wrong), NOW, MessageKind.IMAGE));

        MediaFileInfo video = new MediaFileInfo("/a/right.mp4", "right.mp4", 1000, NOW);
        assertNotNull(MediaSelector.selectForKind(Collections.singletonList(video), NOW, MessageKind.VIDEO));
    }

    @Test
    void rejectsOversizeFiles() {
        MediaFileInfo huge = new MediaFileInfo("/a/huge.jpg", "huge.jpg",
                MediaSelector.DEFAULT_MAX_BYTES + 1, NOW);
        assertNull(MediaSelector.selectForKind(Collections.singletonList(huge), NOW, MessageKind.IMAGE));
    }

    @Test
    void tieBreaksByLargerFile() {
        MediaFileInfo small = new MediaFileInfo("/a/small.jpg", "small.jpg", 100, NOW);
        MediaFileInfo large = new MediaFileInfo("/a/large.jpg", "large.jpg", 200, NOW);

        MediaFileInfo selected = MediaSelector.selectForKind(
                Arrays.asList(small, large), NOW, MessageKind.IMAGE);

        assertNotNull(selected);
        assertEquals("large.jpg", selected.getName());
    }

    @Test
    void mediaKindWhitelistIsComplete() {
        assertTrue(MediaExtensions.allowedFor(MessageKind.IMAGE).contains("jpg"));
        assertTrue(MediaExtensions.allowedFor(MessageKind.VIDEO).contains("mp4"));
        assertTrue(MediaExtensions.allowedFor(MessageKind.VOICE).contains("amr"));
        assertTrue(MediaExtensions.allowedFor(MessageKind.FILE).contains("pdf"));
        assertTrue(MediaExtensions.isMediaKind(MessageKind.IMAGE));
    }
}
