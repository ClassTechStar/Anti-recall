/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.data;

import android.util.Log;

import com.qsboy.antirecall.core.model.MsgEnvelope;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 批量写入器（方案 §7）：≤50 条/批或 500ms 刷新，单事务落库，降低高频通知写入次数。
 * 所有方法线程安全；撤回推断在落库前调用 {@link #flushNow()} 保证消息先于撤回记录写入。
 */
public final class MessageBatchWriter {

    private static final String TAG = "BatchWriter";
    public static final int BATCH_SIZE = 50;
    public static final long FLUSH_DELAY_MS = 500L;

    private final MessageRepository repository;
    private final Object lock = new Object();
    private final List<MsgEnvelope> queue = new ArrayList<>();
    private final ScheduledExecutorService scheduler;

    private ScheduledFuture<?> pendingFlush;
    private boolean closed;

    public MessageBatchWriter(MessageRepository repository) {
        this.repository = repository;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "anti-recall-batch-flush");
            thread.setDaemon(true);
            return thread;
        });
    }

    public void enqueue(MsgEnvelope envelope) {
        if (envelope == null) {
            return;
        }
        synchronized (lock) {
            if (closed) {
                return;
            }
            queue.add(envelope);
            if (queue.size() >= BATCH_SIZE) {
                cancelPendingFlushLocked();
                flushLocked();
            } else if (pendingFlush == null) {
                pendingFlush = scheduler.schedule(this::scheduledFlush,
                        FLUSH_DELAY_MS, TimeUnit.MILLISECONDS);
            }
        }
    }

    public void flushNow() {
        synchronized (lock) {
            cancelPendingFlushLocked();
            flushLocked();
        }
    }

    public int pendingCount() {
        synchronized (lock) {
            return queue.size();
        }
    }

    public void close() {
        synchronized (lock) {
            cancelPendingFlushLocked();
            flushLocked();
            closed = true;
        }
        scheduler.shutdownNow();
    }

    private void scheduledFlush() {
        synchronized (lock) {
            pendingFlush = null;
            if (!closed) {
                flushLocked();
            }
        }
    }

    private void cancelPendingFlushLocked() {
        if (pendingFlush != null) {
            pendingFlush.cancel(false);
            pendingFlush = null;
        }
    }

    private void flushLocked() {
        if (queue.isEmpty()) {
            return;
        }
        List<MsgEnvelope> batch = new ArrayList<>(queue);
        queue.clear();
        try {
            repository.insertBatch(batch);
        } catch (Exception e) {
            // 保留失败批次信息在日志中只记类型与数量，不输出消息正文。
            Log.w(TAG, "flush failed: " + e.getClass().getSimpleName() + " count=" + batch.size());
        }
    }
}
