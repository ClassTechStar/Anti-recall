/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import android.content.ComponentName;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.util.Log;

import com.qsboy.antirecall.App;
import com.qsboy.antirecall.core.privacy.LogRedactor;

/**
 * 通知监听是 2026 主捕获路径。重连时用 getActiveNotifications() 对账（方案 §5.1）。
 */
public class NotificationCaptureService extends NotificationListenerService {

    private static final String TAG = "NotificationCapture";

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        App app = App.get();
        if (app == null) {
            return;
        }
        app.setListenerConnected(true);
        CaptureCoordinator coordinator = app.getCoordinator();
        if (coordinator == null) {
            return;
        }
        coordinator.ensureSeeded();
        StatusBarNotification[] active;
        try {
            active = getActiveNotifications();
        } catch (SecurityException e) {
            active = null;
        }
        if (active == null) {
            return;
        }
        int replayed = 0;
        for (StatusBarNotification sbn : active) {
            if (sbn != null && CaptureTargets.isTarget(sbn.getPackageName())) {
                coordinator.post(NotificationSnapshotFactory.from(this, sbn));
                replayed++;
            }
        }
        Log.i(TAG, "listener connected, replayed=" + replayed);
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null || !CaptureTargets.isTarget(sbn.getPackageName())) {
            return;
        }
        App app = App.get();
        if (app == null || app.getCoordinator() == null) {
            return;
        }
        app.markCapture();
        app.getCoordinator().post(NotificationSnapshotFactory.from(this, sbn));
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null || !CaptureTargets.isTarget(sbn.getPackageName())) {
            return;
        }
        App app = App.get();
        if (app != null && app.getCoordinator() != null) {
            app.getCoordinator().onNotificationRemoved(sbn.getKey());
        }
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        App app = App.get();
        if (app != null) {
            app.setListenerConnected(false);
            if (app.getRepository() != null) {
                app.getRepository().recordEvent(
                        com.qsboy.antirecall.core.model.EventType.PERMISSION_LOST.name(),
                        null, null, null, "listener_disconnected",
                        System.currentTimeMillis());
            }
        }
        CaptureNotifications.postListenerLost(this);
        try {
            requestRebind(new ComponentName(this, NotificationCaptureService.class));
        } catch (Exception e) {
            Log.w(TAG, "rebind failed: " + e.getClass().getSimpleName());
        }
        Log.i(TAG, "listener disconnected, rebind requested; key="
                + LogRedactor.describe("notification-listener"));
    }
}
