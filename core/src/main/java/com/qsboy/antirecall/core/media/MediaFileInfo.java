/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.core.media;

public final class MediaFileInfo {

    private final String path;
    private final String name;
    private final long size;
    private final long lastModified;

    public MediaFileInfo(String path, String name, long size, long lastModified) {
        this.path = path;
        this.name = name == null ? "" : name;
        this.size = size;
        this.lastModified = lastModified;
    }

    public String getPath() {
        return path;
    }

    public String getName() {
        return name;
    }

    public long getSize() {
        return size;
    }

    public long getLastModified() {
        return lastModified;
    }

    public String extension() {
        int index = name.lastIndexOf('.');
        if (index < 0 || index == name.length() - 1) {
            return "";
        }
        return name.substring(index + 1).toLowerCase(java.util.Locale.ROOT);
    }
}
