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
import com.qsboy.antirecall.data.MessageBatchWriter;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.RetentionScheduler;
import com.qsboy.antirecall.data.RuleSetRepository;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.media.MediaScanner;
import com.qsboy.antirecall.media.MediaStoreHelper;

import org.bouncycastle.jce.provider.BouncyCastleProvider;

import java.security.Security;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class App extends Application {

    private static final String TAG = "App";

    private static App instance;

    private ExecutorService ioExecutor;
    private SettingsRepository settings;
    private MessageRepository repository;
    private RuleSetRepository ruleSetRepository;
    private MessageBatchWriter batchWriter;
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
        ensureEd25519Provider();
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
            ruleSetRepository = new RuleSetRepository(database);
            batchWriter = new MessageBatchWriter(repository);
            coordinator = new CaptureCoordinator(this, repository, settings, mediaStore,
                    mediaScanner, ioExecutor, ruleSetRepository, batchWriter);
            ioExecutor.execute(() -> {
                repository.ensureSearchIndex();
                ruleSetRepository.ensureBuiltin();
            });
        } catch (Throwable error) {
            // 数据库密钥/加密库初始化失败时保留明确错误，UI 会展示可诊断信息。
            initError = error;
            Log.e(TAG, "initialization failed: " + error.getClass().getSimpleName());
        }
        CaptureNotifications.ensureChannel(this);
        RetentionScheduler.schedule(this, settings.getRetentionDays());
    }

    /**
     * Android 低版本 JCA 可能不内置 Ed25519，注册 BouncyCastle 提供者用于规则包验签。
     */
    private static void ensureEd25519Provider() {
        try {
            if (Security.getProvider("BC") == null) {
                Security.addProvider(new BouncyCastleProvider());
            }
        } catch (Throwable ignored) {
            // 已内置 Ed25519 的环境（JDK/新系统）无需该提供者。
        }
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        if (batchWriter != null) {
            batchWriter.close();
        }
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

    public RuleSetRepository getRuleSetRepository() {
        return ruleSetRepository;
    }

    public MessageBatchWriter getBatchWriter() {
        return batchWriter;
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
