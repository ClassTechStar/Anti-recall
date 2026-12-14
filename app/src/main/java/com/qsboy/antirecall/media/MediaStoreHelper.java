/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.media;

import android.content.ContentResolver;
import android.content.Context;
import android.graphics.Bitmap;
import android.net.Uri;
import android.util.Log;
import android.webkit.MimeTypeMap;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

/**
 * 媒体只写入 App 自己的外部私有目录，不需要存储权限，也不会被目标 App 清缓存连带删除。
 * 约束：扩展名白名单 + 单文件大小上限（需求 105）。
 */
public final class MediaStoreHelper {

    private static final String TAG = "MediaStore";
    private static final long MAX_BYTES = 20L * 1024 * 1024;
    private static final int MAX_ICON_DIMENSION = 512;
    private static final Set<String> ALLOWED_EXTENSIONS = new HashSet<>(Arrays.asList(
            "jpg", "jpeg", "png", "gif", "webp",
            "mp4", "3gp", "mkv", "webm",
            "amr", "m4a", "mp3", "ogg", "wav", "silk",
            "pdf", "txt", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "zip"));

    private final Context context;
    private final File root;

    public MediaStoreHelper(Context context) {
        this.context = context.getApplicationContext();
        File external = this.context.getExternalFilesDir("media");
        this.root = external != null ? external : new File(this.context.getFilesDir(), "media");
        if (!root.exists() && !root.mkdirs()) {
            Log.w(TAG, "cannot create media dir");
        }
    }

    public File getRoot() {
        return root;
    }

    public SavedMedia saveBitmap(Bitmap bitmap, String mimeHint) {
        if (bitmap == null) {
            return null;
        }
        Bitmap scaled = bitmap;
        int max = Math.max(bitmap.getWidth(), bitmap.getHeight());
        if (max > MAX_ICON_DIMENSION) {
            float ratio = (float) MAX_ICON_DIMENSION / max;
            scaled = Bitmap.createScaledBitmap(bitmap,
                    Math.max(1, (int) (bitmap.getWidth() * ratio)),
                    Math.max(1, (int) (bitmap.getHeight() * ratio)), true);
        }
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Bitmap.CompressFormat format = Bitmap.CompressFormat.PNG;
        String mime = mimeHint == null ? "image/png" : mimeHint;
        if ("image/jpeg".equals(mime) || "image/jpg".equals(mime)) {
            format = Bitmap.CompressFormat.JPEG;
        }
        if (!scaled.compress(format, 90, output)) {
            return null;
        }
        try {
            return saveStream(new ByteArrayInputStream(output.toByteArray()), mime);
        } catch (IOException e) {
            Log.w(TAG, "save icon failed: " + e.getClass().getSimpleName());
            return null;
        } finally {
            if (scaled != bitmap) {
                scaled.recycle();
            }
        }
    }

    public SavedMedia saveRef(String ref, String mimeHint) {
        if (ref == null || ref.trim().isEmpty()) {
            return null;
        }
        String value = ref.trim();
        if (value.startsWith("http://") || value.startsWith("https://")) {
            // 零外联：绝不下载任何远端媒体。
            return null;
        }
        try {
            if (value.startsWith("content://")) {
                Uri uri = Uri.parse(value);
                ContentResolver resolver = context.getContentResolver();
                String mime = mimeHint != null ? mimeHint : resolver.getType(uri);
                try (InputStream input = resolver.openInputStream(uri)) {
                    return input == null ? null : saveStream(input, mime);
                }
            }
            if (value.startsWith("file://")) {
                value = Uri.parse(value).getPath();
            }
            File source = new File(value);
            if (!source.isFile()) {
                return null;
            }
            String mime = mimeHint != null ? mimeHint : guessMime(source.getName());
            try (InputStream input = new FileInputStream(source)) {
                return saveStream(input, mime);
            }
        } catch (Exception e) {
            Log.w(TAG, "save ref failed: " + e.getClass().getSimpleName());
            return null;
        }
    }

    public String sha256(File file) {
        if (file == null || !file.isFile()) {
            return null;
        }
        try (InputStream input = new FileInputStream(file)) {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer, 0, read);
            }
            StringBuilder sb = new StringBuilder();
            for (byte b : digest.digest()) {
                sb.append(String.format(Locale.ROOT, "%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    public void deleteQuietly(String path) {
        if (path == null || !isManagedPath(path)) {
            return;
        }
        File file = new File(path);
        if (file.isFile() && !file.delete()) {
            Log.w(TAG, "cannot delete media file");
        }
    }

    public void clearAll() {
        deleteChildren(root);
    }

    public boolean isManagedPath(String path) {
        try {
            String rootPath = root.getCanonicalPath();
            String filePath = new File(path).getCanonicalPath();
            return filePath.startsWith(rootPath + File.separator);
        } catch (IOException e) {
            return false;
        }
    }

    private SavedMedia saveStream(InputStream input, String mime) throws IOException {
        String safeMime = mime == null ? "application/octet-stream" : mime;
        String extension = extensionFor(safeMime);
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            return null;
        }

        File monthDir = new File(root, new SimpleDateFormat("yyyy-MM", Locale.US).format(new Date()));
        if (!monthDir.exists() && !monthDir.mkdirs()) {
            return null;
        }
        File temp = new File(monthDir, "capture-" + UUID.randomUUID() + ".tmp");
        MessageDigest digest;
        try {
            digest = MessageDigest.getInstance("SHA-256");
        } catch (Exception e) {
            throw new IOException("SHA-256 unavailable", e);
        }
        long total = 0;
        try (FileOutputStream output = new FileOutputStream(temp)) {
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) {
                total += read;
                if (total > MAX_BYTES) {
                    throw new IOException("media too large");
                }
                digest.update(buffer, 0, read);
                output.write(buffer, 0, read);
            }
        } catch (IOException e) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            throw e;
        }

        StringBuilder sb = new StringBuilder();
        for (byte b : digest.digest()) {
            sb.append(String.format(Locale.ROOT, "%02x", b));
        }
        String sha = sb.toString();
        File target = new File(monthDir, sha + "." + extension);
        if (target.exists()) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        } else if (!temp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return null;
        }
        return new SavedMedia(target.getAbsolutePath(), safeMime, total, sha);
    }

    private static String extensionFor(String mime) {
        String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(mime);
        if (extension == null) {
            if ("image/jpeg".equals(mime)) {
                extension = "jpg";
            } else if ("application/octet-stream".equals(mime)) {
                extension = "bin";
            } else {
                extension = mime.substring(Math.max(0, mime.lastIndexOf('/') + 1)).toLowerCase(Locale.ROOT);
            }
        }
        return extension;
    }

    private static String guessMime(String name) {
        String extension = MimeTypeMap.getFileExtensionFromUrl(name);
        String mime = extension == null ? null
                : MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension.toLowerCase(Locale.ROOT));
        return mime == null ? "application/octet-stream" : mime;
    }

    private static void deleteChildren(File directory) {
        File[] children = directory.listFiles();
        if (children == null) {
            return;
        }
        for (File child : children) {
            if (child.isDirectory()) {
                deleteChildren(child);
            } else {
                //noinspection ResultOfMethodCallIgnored
                child.delete();
            }
        }
    }

    public static final class SavedMedia {
        private final String path;
        private final String mime;
        private final long size;
        private final String sha256;

        SavedMedia(String path, String mime, long size, String sha256) {
            this.path = path;
            this.mime = mime;
            this.size = size;
            this.sha256 = sha256;
        }

        public String getPath() {
            return path;
        }

        public String getMime() {
            return mime;
        }

        public long getSize() {
            return size;
        }

        public String getSha256() {
            return sha256;
        }
    }
}
