/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.util;

import android.Manifest;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;

import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

import com.qsboy.antirecall.capture.AccessibilityCaptureService;

public final class PermissionHelper {

    private PermissionHelper() {
    }

    public static boolean hasNotificationAccess(Context context) {
        return NotificationManagerCompat.getEnabledListenerPackages(context)
                .contains(context.getPackageName());
    }

    public static boolean hasAccessibilityService(Context context) {
        String enabled = Settings.Secure.getString(context.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        if (enabled == null) {
            return false;
        }
        ComponentName target = new ComponentName(context, AccessibilityCaptureService.class);
        String targetFlat = target.flattenToString();
        for (String item : enabled.split(":")) {
            String value = item.trim();
            if (value.isEmpty()) {
                continue;
            }
            if (value.equalsIgnoreCase(targetFlat)) {
                return true;
            }
            ComponentName component = ComponentName.unflattenFromString(value);
            if (component != null
                    && target.getPackageName().equals(component.getPackageName())
                    && target.getClassName().equals(component.getClassName())) {
                return true;
            }
        }
        return false;
    }

    public static boolean canPostNotifications(Context context) {
        return NotificationManagerCompat.from(context).areNotificationsEnabled();
    }

    /**
     * 媒体路径②需要读取其他 App 的 Android/data 目录。
     * Android 11+ 必须「所有文件访问」；Android 10 及以下使用传统存储权限。
     */
    public static boolean hasMediaFileAccess(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.READ_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    public static void openMediaFileAccessSettings(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent intent = new Intent("android.settings.MANAGE_APP_ALL_FILES_ACCESS_PERMISSION")
                    .setData(Uri.parse("package:" + context.getPackageName()));
            open(context, intent);
            return;
        }
        openAppDetails(context);
    }

    public static void openNotificationAccess(Context context) {
        open(context, new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS));
    }

    public static void openAccessibility(Context context) {
        open(context, new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS));
    }

    public static void openAppNotificationSettings(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            openAppDetails(context);
            return;
        }
        Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.getPackageName());
        open(context, intent);
    }

    /**
     * 引导用户到目标 App（微信/QQ）的通知设置，开启「显示消息详情」。
     */
    public static void openTargetAppNotificationSettings(Context context, String packageName) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Intent intent = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName);
            open(context, intent);
            return;
        }
        Intent details = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:" + packageName));
        open(context, details);
    }

    public static void openBatteryOptimization(Context context) {
        open(context, new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));
    }

    public static void openAppDetails(Context context) {
        Intent intent = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                .setData(Uri.parse("package:" + context.getPackageName()));
        open(context, intent);
    }

    private static void open(Context context, Intent intent) {
        if (!(context instanceof android.app.Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        try {
            context.startActivity(intent);
        } catch (Exception ignored) {
            // 部分厂商裁剪了设置页，设置页会显示当前状态，不影响主流程。
        }
    }
}
