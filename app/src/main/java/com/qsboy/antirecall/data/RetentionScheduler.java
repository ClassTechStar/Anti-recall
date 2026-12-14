/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.Data;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;

import java.util.concurrent.TimeUnit;

public final class RetentionScheduler {

    private static final String WORK_NAME = "anti-recall-retention";

    private RetentionScheduler() {
    }

    public static void schedule(Context context, int retentionDays) {
        WorkManager workManager = WorkManager.getInstance(context);
        if (retentionDays <= 0) {
            workManager.cancelUniqueWork(WORK_NAME);
            return;
        }
        Data input = new Data.Builder()
                .putInt(RetentionWorker.KEY_RETENTION_DAYS, retentionDays)
                .build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                RetentionWorker.class, 1, TimeUnit.DAYS)
                .setInputData(input)
                .build();
        workManager.enqueueUniquePeriodicWork(WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE, request);
    }
}
