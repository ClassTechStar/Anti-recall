/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.widget.ImageView;

import java.io.File;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * 极简缩略图加载器：固定线程池 + LruCache，避免为一张图引入额外图片库。
 */
public final class MediaThumbnailLoader {

    private static final MediaThumbnailLoader INSTANCE = new MediaThumbnailLoader();

    private final ExecutorService executor = Executors.newFixedThreadPool(2);
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache;

    private MediaThumbnailLoader() {
        int maxMemory = (int) (Runtime.getRuntime().maxMemory() / 1024);
        cache = new LruCache<String, Bitmap>(maxMemory / 8) {
            @Override
            protected int sizeOf(String key, Bitmap value) {
                return value.getByteCount() / 1024;
            }
        };
    }

    public static MediaThumbnailLoader get() {
        return INSTANCE;
    }

    public void load(ImageView imageView, String path, String mime, String kind) {
        if (!isImage(path, mime)) {
            imageView.setTag(null);
            imageView.setImageBitmap(null);
            return;
        }
        imageView.setTag(path);
        Bitmap cached = cache.get(path);
        if (cached != null) {
            imageView.setImageBitmap(cached);
            return;
        }
        executor.execute(() -> {
            Bitmap bitmap = decode(path, 320);
            if (bitmap != null) {
                cache.put(path, bitmap);
            }
            mainHandler.post(() -> {
                if (path.equals(imageView.getTag())) {
                    imageView.setImageBitmap(bitmap);
                }
            });
        });
    }

    public void loadFull(ImageView imageView, String path) {
        imageView.setTag(path);
        executor.execute(() -> {
            Bitmap bitmap = decode(path, 2048);
            mainHandler.post(() -> {
                if (path.equals(imageView.getTag())) {
                    imageView.setImageBitmap(bitmap);
                }
            });
        });
    }

    public static boolean isImage(String path, String mime) {
        if (mime != null && mime.toLowerCase(Locale.ROOT).startsWith("image/")) {
            return true;
        }
        if (path == null) {
            return false;
        }
        String lower = path.toLowerCase(Locale.ROOT);
        return lower.endsWith(".jpg") || lower.endsWith(".jpeg") || lower.endsWith(".png")
                || lower.endsWith(".gif") || lower.endsWith(".webp") || lower.endsWith(".heic")
                || lower.endsWith(".heif") || lower.endsWith(".bmp");
    }

    private static Bitmap decode(String path, int maxSize) {
        File file = new File(path);
        if (!file.isFile()) {
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            return null;
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sample > maxSize) {
            sample *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        options.inPreferredConfig = Bitmap.Config.RGB_565;
        return BitmapFactory.decodeFile(path, options);
    }
}
