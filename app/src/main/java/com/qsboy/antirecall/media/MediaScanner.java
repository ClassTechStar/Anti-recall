/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.media;

import android.content.Context;
import android.os.Environment;
import android.os.SystemClock;

import com.qsboy.antirecall.capture.CaptureTargets;
import com.qsboy.antirecall.core.media.MediaExtensions;
import com.qsboy.antirecall.core.media.MediaFileInfo;
import com.qsboy.antirecall.core.media.MediaSelector;
import com.qsboy.antirecall.core.model.MessageKind;
import com.qsboy.antirecall.util.PermissionHelper;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 媒体路径②：在用户显式授予「所有文件访问」后，扫描目标 App 的缓存目录，
 * 按 mtime 与消息时间窗口关联。目录结构随微信/QQ 版本变化，扫描是尽力而为。
 */
public final class MediaScanner {

    private static final long CACHE_TTL_MS = 15_000L;
    private static final long RECENT_WINDOW_MS = 60L * 60 * 1000;
    private static final int MAX_FILES = 4_000;
    private static final int MAX_DEPTH = 3;

    private final Context context;
    private final Map<String, CacheEntry> cache = new HashMap<>();

    public MediaScanner(Context context) {
        this.context = context.getApplicationContext();
    }

    public boolean hasAccess() {
        return PermissionHelper.hasMediaFileAccess(context);
    }

    public MediaFileInfo find(String packageName, MessageKind kind, long messageTime) {
        if (!hasAccess() || !MediaExtensions.isMediaKind(kind) || messageTime <= 0) {
            return null;
        }
        String key = packageName + "|" + kind.name();
        CacheEntry cached = cache.get(key);
        // 新消息晚于上次扫描时间时必须重新扫描，避免 15s 缓存漏掉刚写入的媒体。
        if (cached != null && messageTime > cached.loadedAtWall) {
            cache.remove(key);
        }
        List<MediaFileInfo> files = scan(packageName, kind);
        return MediaSelector.selectForKind(files, messageTime, kind);
    }

    public List<MediaFileInfo> scan(String packageName, MessageKind kind) {
        if (!hasAccess() || !CaptureTargets.isTarget(packageName)) {
            return Collections.emptyList();
        }
        String key = packageName + "|" + kind.name();
        long now = SystemClock.elapsedRealtime();
        CacheEntry cached = cache.get(key);
        if (cached != null && now - cached.loadedAt < CACHE_TTL_MS) {
            return cached.files;
        }
        List<MediaFileInfo> files = new ArrayList<>();
        Set<String> extensions = MediaExtensions.allowedFor(kind);
        long since = System.currentTimeMillis() - RECENT_WINDOW_MS;
        int[] budget = new int[]{MAX_FILES};
        for (File root : rootsFor(packageName, kind)) {
            collect(root, 0, extensions, since, files, budget);
            if (budget[0] <= 0) {
                break;
            }
        }
        List<MediaFileInfo> result = Collections.unmodifiableList(files);
        cache.put(key, new CacheEntry(result, now, System.currentTimeMillis()));
        return result;
    }

    private void collect(File directory, int depth, Set<String> extensions, long since,
                         List<MediaFileInfo> out, int[] budget) {
        if (directory == null || !directory.isDirectory() || depth > MAX_DEPTH || budget[0] <= 0) {
            return;
        }
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (budget[0] <= 0) {
                return;
            }
            if (child == null || child.isHidden()) {
                continue;
            }
            if (child.isDirectory()) {
                collect(child, depth + 1, extensions, since, out, budget);
                continue;
            }
            budget[0]--;
            String name = child.getName();
            int dot = name.lastIndexOf('.');
            if (dot < 0) {
                continue;
            }
            String extension = name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
            if (!extensions.contains(extension)) {
                continue;
            }
            long modified = child.lastModified();
            if (modified < since) {
                continue;
            }
            out.add(new MediaFileInfo(child.getAbsolutePath(), name, child.length(), modified));
        }
    }

    private List<File> rootsFor(String packageName, MessageKind kind) {
        File root = new File(Environment.getExternalStorageDirectory(), "Android/data/" + packageName);
        List<File> roots = new ArrayList<>();
        if (CaptureTargets.WECHAT.equals(packageName)) {
            switch (kind) {
                case IMAGE:
                    addGlob(roots, root, "MicroMsg/*/image2");
                    addGlob(roots, root, "MicroMsg/*/image");
                    addGlob(roots, root, "MicroMsg/*/emoji");
                    break;
                case VIDEO:
                    addGlob(roots, root, "MicroMsg/*/video");
                    addGlob(roots, root, "MicroMsg/*/shortvideo");
                    break;
                case VOICE:
                    addGlob(roots, root, "MicroMsg/*/voice2");
                    break;
                case FILE:
                    addGlob(roots, root, "MicroMsg/Download");
                    addGlob(roots, root, "MicroMsg/*/Download");
                    break;
                default:
                    break;
            }
        } else if (CaptureTargets.QQ.equals(packageName) || CaptureTargets.TIM.equals(packageName)) {
            String tencent = CaptureTargets.QQ.equals(packageName) ? "MobileQQ" : "TIM";
            switch (kind) {
                case IMAGE:
                    addGlob(roots, root, "Tencent/" + tencent + "/photo");
                    addGlob(roots, root, "Tencent/" + tencent + "/thumb");
                    break;
                case VIDEO:
                    addGlob(roots, root, "Tencent/" + tencent + "/video");
                    break;
                case VOICE:
                    addGlob(roots, root, "Tencent/" + tencent + "/ptt");
                    break;
                case FILE:
                    addGlob(roots, root, "Tencent/" + tencent + "/file_recv");
                    addGlob(roots, root, "Tencent/" + tencent + "/file");
                    break;
                default:
                    break;
            }
        }
        return roots;
    }

    private void addGlob(List<File> roots, File base, String pattern) {
        List<File> current = new ArrayList<>();
        current.add(base);
        for (String segment : pattern.split("/")) {
            List<File> next = new ArrayList<>();
            for (File file : current) {
                if ("*".equals(segment)) {
                    File[] children = file.listFiles();
                    if (children == null) {
                        continue;
                    }
                    for (File child : children) {
                        if (child.isDirectory() && !child.isHidden()) {
                            next.add(child);
                        }
                    }
                } else {
                    File child = new File(file, segment);
                    if (child.isDirectory()) {
                        next.add(child);
                    }
                }
            }
            current = next;
            if (current.isEmpty()) {
                return;
            }
        }
        roots.addAll(current);
    }

    private static final class CacheEntry {
        private final List<MediaFileInfo> files;
        private final long loadedAt;
        private final long loadedAtWall;

        private CacheEntry(List<MediaFileInfo> files, long loadedAt, long loadedAtWall) {
            this.files = files;
            this.loadedAt = loadedAt;
            this.loadedAtWall = loadedAtWall;
        }
    }
}
