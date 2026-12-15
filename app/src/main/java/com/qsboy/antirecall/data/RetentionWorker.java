/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.qsboy.antirecall.App;

public class RetentionWorker extends Worker {

    public static final String KEY_RETENTION_DAYS = "retention_days";

    private static final String TAG = "Retention";

    public RetentionWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    @NonNull
    @Override
    public Result doWork() {
        App app = App.get();
        if (app == null || app.getRepository() == null) {
            return Result.success();
        }
        int days = getInputData().getInt(KEY_RETENTION_DAYS,
                SettingsRepository.DEFAULT_RETENTION_DAYS);
        try {
            if (app.getSettings() != null && app.getSettings().isOnlyRecalled()) {
                // Recall-Only 场景：普通消息 24h 滚动删除，撤回消息保留（方案 §13）。
                app.getRepository().pruneNonRecalledBefore(
                        System.currentTimeMillis() - 24L * 60 * 60 * 1000);
            }
            app.getRepository().prune(days);
            if (app.getSettings() != null) {
                long maxMediaBytes = app.getSettings().getMaxMediaBytes();
                if (maxMediaBytes > 0) {
                    app.getRepository().pruneMediaToBytes(maxMediaBytes);
                }
            }
        } catch (Exception e) {
            Log.w(TAG, "prune failed: " + e.getClass().getSimpleName());
            return Result.retry();
        }
        return Result.success();
    }
}
