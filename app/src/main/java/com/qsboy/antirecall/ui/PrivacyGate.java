/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

/**
 * 隐私锁会话状态：进程内解锁一次，进程被杀后重新要求 PIN。
 */
public final class PrivacyGate {

    private static volatile boolean unlocked;

    private PrivacyGate() {
    }

    public static boolean isUnlocked() {
        return unlocked;
    }

    public static void unlock() {
        unlocked = true;
    }

    public static void lock() {
        unlocked = false;
    }
}
