/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

public final class CaptureTargets {

    public static final String WECHAT = "com.tencent.mm";
    public static final String QQ = "com.tencent.mobileqq";
    public static final String TIM = "com.tencent.tim";

    private static final Set<String> TARGETS = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(WECHAT, QQ, TIM)));

    private CaptureTargets() {
    }

    public static boolean isTarget(String packageName) {
        return packageName != null && TARGETS.contains(packageName);
    }

    public static String label(String packageName) {
        if (WECHAT.equals(packageName)) {
            return "微信";
        }
        if (QQ.equals(packageName)) {
            return "QQ";
        }
        if (TIM.equals(packageName)) {
            return "TIM";
        }
        return packageName == null ? "" : packageName;
    }
}
