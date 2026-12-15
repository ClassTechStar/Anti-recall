/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.util;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

import java.util.Locale;

/**
 * 厂商自启动/后台白名单设置页直达（方案 §9）。覆盖华为/荣耀/小米/OPPO/vivo/三星/魅族/一加，
 * 任一跳转失败回退到应用详情页。
 */
public final class AutoStartHelper {

    private AutoStartHelper() {
    }

    public static String manufacturerLabel() {
        String brand = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        return brand.isEmpty() ? "Android" : brand;
    }

    public static boolean openAutoStartSettings(Context context) {
        Intent[] candidates = candidates(Build.MANUFACTURER, Build.BRAND);
        for (Intent intent : candidates) {
            if (tryOpen(context, intent)) {
                return true;
            }
        }
        PermissionHelper.openAppDetails(context);
        return false;
    }

    static Intent[] candidates(String manufacturer, String brand) {
        String maker = ((manufacturer == null ? "" : manufacturer) + " "
                + (brand == null ? "" : brand)).toLowerCase(Locale.ROOT);
        if (maker.contains("xiaomi") || maker.contains("redmi")) {
            return new Intent[]{
                    component("com.miui.securitycenter",
                            "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                    component("com.miui.securitycenter",
                            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity")
            };
        }
        if (maker.contains("huawei") || maker.contains("honor")) {
            return new Intent[]{
                    component("com.huawei.systemmanager",
                            "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
                    component("com.huawei.systemmanager",
                            "com.huawei.systemmanager.optimize.process.ProtectActivity")
            };
        }
        if (maker.contains("oppo") || maker.contains("realme") || maker.contains("oneplus")) {
            return new Intent[]{
                    component("com.coloros.safecenter",
                            "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                    component("com.oplus.safecenter",
                            "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
                    component("com.oppo.safe",
                            "com.oppo.safe.permission.startup.StartupAppListActivity")
            };
        }
        if (maker.contains("vivo") || maker.contains("iqoo")) {
            return new Intent[]{
                    component("com.vivo.permissionmanager",
                            "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                    component("com.iqoo.secure",
                            "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity")
            };
        }
        if (maker.contains("samsung")) {
            return new Intent[]{
                    component("com.samsung.android.lool",
                            "com.samsung.android.sm.battery.ui.BatteryActivity"),
                    component("com.samsung.android.sm_cn",
                            "com.samsung.android.sm.ui.battery.BatteryActivity")
            };
        }
        if (maker.contains("meizu")) {
            return new Intent[]{
                    component("com.meizu.safe",
                            "com.meizu.safe.permission.SmartBGActivity"),
                    component("com.meizu.safe",
                            "com.meizu.safe.security.ShowPermissionActivity")
            };
        }
        return new Intent[0];
    }

    private static Intent component(String packageName, String className) {
        return new Intent().setComponent(new ComponentName(packageName, className));
    }

    private static boolean tryOpen(Context context, Intent intent) {
        if (intent == null) {
            return false;
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            if (context.getPackageManager().resolveActivity(intent, 0) == null) {
                return false;
            }
            context.startActivity(intent);
            return true;
        } catch (Exception e) {
            return false;
        }
    }
}
