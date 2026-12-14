/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall;

import android.app.Application;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;

import com.qsboy.antirecall.capture.CaptureCoordinator;
import com.qsboy.antirecall.capture.CaptureNotifications;
import com.qsboy.antirecall.data.AppDatabase;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.RetentionScheduler;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.media.MediaScanner;
import com.qsboy.antirecall.media.MediaStoreHelper;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {

    private static final String TAG = "App";

    private static App instance;

    private ExecutorService ioExecutor;
    private SettingsRepository settings;
    private MessageRepository repository;
    private CaptureCoordinator coordinator;
    private MediaStoreHelper mediaStore;
    private MediaScanner mediaScanner;
    private Throwable initError;

    private volatile boolean listenerConnected;
    private volatile long lastCaptureAt;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        ioExecutor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable, "anti-recall-io");
            thread.setPriority(Thread.NORM_PRIORITY - 1);
            return thread;
        });
        settings = new SettingsRepository(this);
        AppCompatDelegate.setDefaultNightMode(settings.getThemeMode());
        try {
            mediaStore = new MediaStoreHelper(this);
            mediaScanner = new MediaScanner(this);
            AppDatabase database = AppDatabase.create(this);
            repository = new MessageRepository(this, database, mediaStore, settings);
            coordinator = new CaptureCoordinator(this, repository, settings, mediaStore,
                    mediaScanner, ioExecutor);
        } catch (Throwable error) {
            // 数据库密钥/加密库初始化失败时保留明确错误，UI 会展示可诊断信息。
            initError = error;
            Log.e(TAG, "initialization failed: " + error.getClass().getSimpleName());
        }
        CaptureNotifications.ensureChannel(this);
        RetentionScheduler.schedule(this, settings.getRetentionDays());
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        if (ioExecutor != null) {
            ioExecutor.shutdown();
        }
    }

    public static App get() {
        return instance;
    }

    public SettingsRepository getSettings() {
        return settings;
    }

    public MessageRepository getRepository() {
        return repository;
    }

    public CaptureCoordinator getCoordinator() {
        return coordinator;
    }

    public MediaStoreHelper getMediaStore() {
        return mediaStore;
    }

    public MediaScanner getMediaScanner() {
        return mediaScanner;
    }

    public ExecutorService getIoExecutor() {
        return ioExecutor;
    }

    public Throwable getInitError() {
        return initError;
    }

    public boolean isListenerConnected() {
        return listenerConnected;
    }

    public void setListenerConnected(boolean connected) {
        this.listenerConnected = connected;
    }

    public long getLastCaptureAt() {
        return lastCaptureAt;
    }

    public void markCapture() {
        this.lastCaptureAt = System.currentTimeMillis();
    }
}
