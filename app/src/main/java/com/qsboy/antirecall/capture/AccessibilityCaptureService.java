/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.capture;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;

import com.qsboy.antirecall.App;

/**
 * 无障碍只做「撤回文案」增强，不做全量抓屏。
 * 2026 QQ NT 节点树不稳定，抓屏主路径已废弃（方案 §6.4）。
 */
@SuppressWarnings("deprecation")
public class AccessibilityCaptureService extends AccessibilityService {

    private static final long SCAN_INTERVAL_MS = 1_500L;
    private static final long DUPLICATE_WINDOW_MS = 60_000L;
    private static final int MAX_NODES = 500;
    private static final int MAX_DEPTH = 40;

    private long lastScanAt;
    private long lastRecallAt;
    private String lastRecallText;

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getPackageName() == null) {
            return;
        }
        String packageName = event.getPackageName().toString();
        if (!CaptureTargets.isTarget(packageName)) {
            return;
        }
        App app = App.get();
        if (app != null && app.getSettings() != null
                && !app.getSettings().isScreenCaptureEnabled()) {
            // 场景预设可能关闭聊天页抓屏增强（方案 §13 Performance/Privacy）。
            return;
        }
        long now = System.currentTimeMillis();
        if (now - lastScanAt < SCAN_INTERVAL_MS) {
            return;
        }
        lastScanAt = now;

        AccessibilityNodeInfo source = null;
        String recallText = null;
        try {
            source = event.getSource();
            if (source != null) {
                recallText = findRecallText(source, 0, new int[]{MAX_NODES});
            }
        } catch (Exception ignored) {
            recallText = null;
        } finally {
            if (source != null) {
                source.recycle();
            }
        }

        if (recallText == null) {
            AccessibilityNodeInfo root = getRootInActiveWindow();
            if (root == null) {
                return;
            }
            recallText = findRecallText(root, 0, new int[]{MAX_NODES});
        }
        if (recallText == null
                || (recallText.equals(lastRecallText) && now - lastRecallAt < DUPLICATE_WINDOW_MS)) {
            return;
        }
        lastRecallText = recallText;
        lastRecallAt = now;
        if (app != null && app.getCoordinator() != null) {
            app.getCoordinator().accessibilityRecall(packageName, recallText);
        }
    }

    private String findRecallText(AccessibilityNodeInfo node, int depth, int[] budget) {
        if (node == null || depth > MAX_DEPTH || budget[0] <= 0) {
            return null;
        }
        budget[0]--;
        CharSequence text = node.getText();
        if (text != null) {
            String value = text.toString().trim();
            if (!value.isEmpty() && value.length() <= 80
                    && (value.contains("撤回了一条消息") || value.contains("recalled a message"))) {
                return value;
            }
        }
        int childCount = node.getChildCount();
        for (int i = 0; i < childCount; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) {
                continue;
            }
            try {
                String result = findRecallText(child, depth + 1, budget);
                if (result != null) {
                    return result;
                }
            } finally {
                child.recycle();
            }
        }
        return null;
    }

    @Override
    public void onInterrupt() {
        // 无中断处理
    }
}
