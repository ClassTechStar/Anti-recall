/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

import com.qsboy.antirecall.data.RetentionScheduler;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.util.PermissionHelper;

/**
 * 开机/升级后检查权限状态并重建清理任务。
 * 通知监听本身由系统重绑，这里不尝试绕过系统权限。
 */
public class BootReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null || intent.getAction() == null) {
            return;
        }
        String action = intent.getAction();
        if (!Intent.ACTION_BOOT_COMPLETED.equals(action)
                && !Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)) {
            return;
        }
        if (!PermissionHelper.hasNotificationAccess(context)) {
            CaptureNotifications.postListenerLost(context);
        }
        SettingsRepository settings = new SettingsRepository(context);
        RetentionScheduler.schedule(context, settings.getRetentionDays());
    }
}
