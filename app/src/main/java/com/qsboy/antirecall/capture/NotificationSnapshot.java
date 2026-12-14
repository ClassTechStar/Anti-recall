/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import android.graphics.drawable.Icon;

import com.qsboy.antirecall.core.model.RawNotification;

/**
 * 通知快照：RawNotification 供 core 解析，Icon 在 IO 线程再解码保存，避免主线程做磁盘 I/O。
 */
public final class NotificationSnapshot {

    private final RawNotification raw;
    private final Icon largeIcon;

    public NotificationSnapshot(RawNotification raw, Icon largeIcon) {
        this.raw = raw;
        this.largeIcon = largeIcon;
    }

    public RawNotification getRaw() {
        return raw;
    }

    public Icon getLargeIcon() {
        return largeIcon;
    }
}
