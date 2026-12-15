/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.net.Uri;
import android.os.Bundle;
import android.text.format.Formatter;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;

import com.qsboy.antirecall.App;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.capture.CaptureTargets;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.entity.EventEntity;
import com.qsboy.antirecall.data.model.CountRow;
import com.qsboy.antirecall.databinding.ActivityDiagnosticsBinding;
import com.qsboy.antirecall.export.DiagnosticsExporter;
import com.qsboy.antirecall.util.PermissionHelper;

import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;

public class DiagnosticsActivity extends BaseActivity {

    private ActivityDiagnosticsBinding binding;

    private final ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/json"),
                    this::exportTo);

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityDiagnosticsBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applySystemBarInsets(binding.getRoot());
        setSupportActionBar(binding.toolbar);
        binding.toolbar.setNavigationOnClickListener(view -> finish());

        binding.btnWechat.setOnClickListener(view ->
                PermissionHelper.openTargetAppNotificationSettings(this, CaptureTargets.WECHAT));
        binding.btnAccessibility.setOnClickListener(view ->
                PermissionHelper.openAccessibility(this));
        binding.btnMediaAccess.setOnClickListener(view ->
                PermissionHelper.openMediaFileAccessSettings(this));
        binding.btnClearEvents.setOnClickListener(view -> clearEvents());
        binding.btnExportDiagnostics.setOnClickListener(view ->
                exportLauncher.launch("anti-recall-diagnostics.json"));
        load();
    }

    private void exportTo(Uri uri) {
        if (uri == null) {
            return;
        }
        App app = App.get();
        if (app == null || app.getRepository() == null) {
            return;
        }
        Toast.makeText(this, R.string.diagnostics_export_running, Toast.LENGTH_SHORT).show();
        app.getIoExecutor().execute(() -> {
            String error = null;
            try (OutputStream output = getContentResolver().openOutputStream(uri)) {
                if (output == null) {
                    throw new IllegalStateException("openOutputStream failed");
                }
                String json = DiagnosticsExporter.build(this, app.getRepository(),
                        app.getRuleSetRepository(), app.getSettings());
                output.write(json.getBytes(StandardCharsets.UTF_8));
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            String finalError = error;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Toast.makeText(this, finalError == null
                                ? getString(R.string.diagnostics_export_done)
                                : getString(R.string.diagnostics_export_failed, finalError),
                        Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void load() {
        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null) {
            binding.summary.setText(R.string.error_db_init_title);
            return;
        }
        App.get().getIoExecutor().execute(() -> {
            int messages = repository.countMessages();
            int recalls = repository.countRecalls();
            int conversations = repository.countConversations();
            int mediaCount = repository.countMedia();
            long mediaBytes = repository.totalMediaBytes();
            String size = Formatter.formatFileSize(this, mediaBytes);
            String summary = getString(R.string.diagnostics_summary,
                    messages, recalls, conversations, mediaCount, size);

            String packageStats = buildCounts(repository.countByPackage());
            String recallStats = buildRecallCounts(repository.countRecallsByStatus());
            String eventStats = buildCounts(repository.countEventsByType());
            String recent = buildRecent(repository.recentEvents(40));

            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                binding.summary.setText(summary);
                binding.packageStats.setText(packageStats);
                binding.recallStats.setText(recallStats);
                binding.eventStats.setText(eventStats);
                binding.recentEvents.setText(recent);
            });
        });
    }

    private String buildCounts(List<CountRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return "—";
        }
        StringBuilder builder = new StringBuilder();
        for (CountRow row : rows) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            String name = MessageText.channel(this, row.name);
            builder.append(name).append(": ").append(row.count);
        }
        return builder.toString();
    }

    private String buildRecallCounts(List<CountRow> rows) {
        if (rows == null || rows.isEmpty()) {
            return "—";
        }
        StringBuilder builder = new StringBuilder();
        for (CountRow row : rows) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(recallStatusLabel(row.name)).append(": ").append(row.count);
        }
        return builder.toString();
    }

    private String buildRecent(List<EventEntity> events) {
        if (events == null || events.isEmpty()) {
            return getString(R.string.diagnostics_no_events);
        }
        StringBuilder builder = new StringBuilder();
        for (EventEntity event : events) {
            if (builder.length() > 0) {
                builder.append('\n');
            }
            builder.append(TimeFormat.format(this, event.createdAt))
                    .append(" · ").append(event.type);
            if (event.conversationTitle != null && !event.conversationTitle.isEmpty()) {
                builder.append(" · ").append(event.conversationTitle);
            }
            if (!event.detail.isEmpty()) {
                builder.append(" · ").append(event.detail);
            }
        }
        return builder.toString();
    }

    private String recallStatusLabel(String status) {
        if ("RECALLED".equals(status)) {
            return getString(R.string.recall_status_recalled);
        }
        if ("SUSPECTED".equals(status)) {
            return getString(R.string.recall_status_suspected);
        }
        return getString(R.string.recall_status_weak);
    }

    private void clearEvents() {
        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null) {
            return;
        }
        App.get().getIoExecutor().execute(() -> {
            repository.clearEvents();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) {
                    return;
                }
                Toast.makeText(this, R.string.diagnostics_cleared, Toast.LENGTH_SHORT).show();
                load();
            });
        });
    }
}
