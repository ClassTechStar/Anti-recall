/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.Manifest;
import android.content.Context;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.text.format.Formatter;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.content.ContextCompat;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.qsboy.antirecall.App;
import com.qsboy.antirecall.BuildConfig;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.backup.BackupManager;
import com.qsboy.antirecall.core.rules.RulePack;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.RetentionScheduler;
import com.qsboy.antirecall.data.RuleSetRepository;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.data.entity.RuleSetEntity;
import com.qsboy.antirecall.databinding.FragmentSettingsBinding;
import com.qsboy.antirecall.export.ExportManager;
import com.qsboy.antirecall.util.AutoStartHelper;
import com.qsboy.antirecall.util.PermissionHelper;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.Arrays;
import java.util.List;

public class SettingsFragment extends Fragment {

    private FragmentSettingsBinding binding;

    private int messageCount;
    private int recallCount;
    private long mediaBytes;

    private final ActivityResultLauncher<String> mediaAccessLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    granted -> refreshStatus());

    private final ActivityResultLauncher<String> exportLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/octet-stream"),
                    uri -> exportTo(uri));
    private String pendingExportFormat;

    private final ActivityResultLauncher<String> backupLauncher =
            registerForActivityResult(new ActivityResultContracts.CreateDocument("application/octet-stream"),
                    this::backupTo);
    private char[] pendingBackupPassword;

    private final ActivityResultLauncher<String[]> restoreLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(),
                    uri -> showRestorePasswordDialog(uri));

    private final ActivityResultLauncher<String[]> rulePackLauncher =
            registerForActivityResult(new ActivityResultContracts.OpenDocument(),
                    this::importRulePack);

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentSettingsBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        SettingsRepository settings = App.get() == null ? null : App.get().getSettings();
        if (settings == null) {
            disableAll();
            return;
        }

        bindSwitches(settings);
        bindRuleControls(settings);
        binding.rowRetention.setOnClickListener(view1 -> showRetentionDialog(settings));
        binding.btnNotificationAccess.setOnClickListener(view1 ->
                PermissionHelper.openNotificationAccess(requireContext()));
        binding.btnAccessibility.setOnClickListener(view1 ->
                PermissionHelper.openAccessibility(requireContext()));
        binding.btnPostNotifications.setOnClickListener(view1 ->
                PermissionHelper.openAppNotificationSettings(requireContext()));
        binding.btnBattery.setOnClickListener(view1 ->
                PermissionHelper.openBatteryOptimization(requireContext()));
        binding.btnClear.setOnClickListener(view1 -> confirmClear());
        binding.btnMediaAccess.setOnClickListener(view1 -> requestMediaAccess());
        binding.btnClearBlacklist.setOnClickListener(view1 -> clearBlacklist());
        binding.rowMediaQuota.setOnClickListener(view1 -> showQuotaDialog(settings));
        binding.rowTheme.setOnClickListener(view1 -> showThemeDialog(settings));
        binding.rowDiagnostics.setOnClickListener(view1 ->
                startActivity(new android.content.Intent(requireContext(), DiagnosticsActivity.class)));
        // S5 数据导出/备份入口在对应模块接通前保持隐藏。
        binding.rowExport.setVisibility(View.VISIBLE);
        binding.rowExport.setOnClickListener(view1 -> showExportDialog());
        binding.rowBackup.setVisibility(View.VISIBLE);
        binding.rowBackup.setOnClickListener(view1 -> showBackupPasswordDialog());
        binding.rowRestore.setVisibility(View.VISIBLE);
        binding.rowRestore.setOnClickListener(view1 ->
                restoreLauncher.launch(new String[]{"application/octet-stream", "*/*"}));

        binding.versionValue.setText(getString(R.string.settings_version, BuildConfig.VERSION_NAME));
        updateRetention(settings);
        updateQuota(settings);
        updateTheme(settings);
        updateBlacklist(settings);

        MessageRepository repository = App.get().getRepository();
        if (repository == null) {
            disableAll();
            return;
        }
        binding.dbPathValue.setText(getString(R.string.settings_db_path_value,
                repository.getDatabasePath()));
        repository.observeMessageCount().observe(getViewLifecycleOwner(), value -> {
            messageCount = value == null ? 0 : value;
            renderStats();
        });
        repository.observeRecallCount().observe(getViewLifecycleOwner(), value -> {
            recallCount = value == null ? 0 : value;
            renderStats();
        });
        repository.observeMediaBytes().observe(getViewLifecycleOwner(), value -> {
            mediaBytes = value == null ? 0L : value;
            renderStats();
        });

        refreshStatus();
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshStatus();
        SettingsRepository settings = App.get() == null ? null : App.get().getSettings();
        if (settings != null) {
            updateBlacklist(settings);
            updateScene(settings);
            syncSwitches(settings);
        }
        refreshRuleStatus();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (pendingBackupPassword != null) {
            Arrays.fill(pendingBackupPassword, '\0');
            pendingBackupPassword = null;
        }
        binding = null;
    }

    private void bindSwitches(SettingsRepository settings) {
        binding.switchCapture.setChecked(settings.isCaptureEnabled());
        binding.switchIgnoreSelf.setChecked(settings.isIgnoreSelf());
        binding.switchIgnoreGroupSystem.setChecked(settings.isIgnoreGroupSystem());
        binding.switchMedia.setChecked(settings.isMediaCaptureEnabled());
        binding.switchAlerts.setChecked(settings.isAlertsEnabled());
        binding.switchRemovalSuspects.setChecked(settings.isRemovalSuspectsEnabled());
        binding.switchMediaScan.setChecked(settings.isMediaScanEnabled());
        binding.switchOnlyRecalled.setChecked(settings.isOnlyRecalled());

        binding.switchCapture.setOnCheckedChangeListener((button, checked) ->
                settings.setCaptureEnabled(checked));
        binding.switchIgnoreSelf.setOnCheckedChangeListener((button, checked) ->
                settings.setIgnoreSelf(checked));
        binding.switchIgnoreGroupSystem.setOnCheckedChangeListener((button, checked) ->
                settings.setIgnoreGroupSystem(checked));
        binding.switchMedia.setOnCheckedChangeListener((button, checked) ->
                settings.setMediaCaptureEnabled(checked));
        binding.switchAlerts.setOnCheckedChangeListener((button, checked) ->
                settings.setAlertsEnabled(checked));
        binding.switchRemovalSuspects.setOnCheckedChangeListener((button, checked) ->
                settings.setRemovalSuspectsEnabled(checked));
        binding.switchMediaScan.setOnCheckedChangeListener((button, checked) -> {
            settings.setMediaScanEnabled(checked);
            if (checked && !PermissionHelper.hasMediaFileAccess(requireContext())) {
                requestMediaAccess();
            }
        });
        binding.switchOnlyRecalled.setOnCheckedChangeListener((button, checked) -> {
            settings.setOnlyRecalled(checked);
            if (!checked && App.get() != null && App.get().getCoordinator() != null) {
                App.get().getCoordinator().flushPending();
            }
        });
        binding.switchRecallNotify.setChecked(settings.isRecallNotifyEnabled());
        binding.switchRecallNotify.setOnCheckedChangeListener((button, checked) ->
                settings.setRecallNotifyEnabled(checked));
        binding.switchScreenCapture.setChecked(settings.isScreenCaptureEnabled());
        binding.switchScreenCapture.setOnCheckedChangeListener((button, checked) ->
                settings.setScreenCaptureEnabled(checked));
        binding.switchPrivacyLock.setChecked(
                settings.isPrivacyLockEnabled() && settings.hasPrivacyPin());
        binding.switchPrivacyLock.setOnCheckedChangeListener((button, checked) ->
                onPrivacyLockToggled(settings, checked));
    }

    private void syncSwitches(SettingsRepository settings) {
        binding.switchCapture.setChecked(settings.isCaptureEnabled());
        binding.switchIgnoreSelf.setChecked(settings.isIgnoreSelf());
        binding.switchIgnoreGroupSystem.setChecked(settings.isIgnoreGroupSystem());
        binding.switchMedia.setChecked(settings.isMediaCaptureEnabled());
        binding.switchAlerts.setChecked(settings.isAlertsEnabled());
        binding.switchRemovalSuspects.setChecked(settings.isRemovalSuspectsEnabled());
        binding.switchMediaScan.setChecked(settings.isMediaScanEnabled());
        binding.switchOnlyRecalled.setChecked(settings.isOnlyRecalled());
        binding.switchRecallNotify.setChecked(settings.isRecallNotifyEnabled());
        binding.switchScreenCapture.setChecked(settings.isScreenCaptureEnabled());
        binding.switchPrivacyLock.setChecked(
                settings.isPrivacyLockEnabled() && settings.hasPrivacyPin());
    }

    private void bindRuleControls(SettingsRepository settings) {
        binding.rowImportRule.setOnClickListener(view ->
                rulePackLauncher.launch(new String[]{"application/json", "*/*"}));
        binding.rowRollbackRule.setOnClickListener(view -> rollbackRulePack());
        binding.rowScene.setOnClickListener(view -> showSceneDialog(settings));
        binding.btnAutoStart.setOnClickListener(view -> showAutoStartGuide());
        updateScene(settings);
    }

    private void updateScene(SettingsRepository settings) {
        if (binding == null) {
            return;
        }
        String scene = settings.getScenePreset();
        int label;
        if (SettingsRepository.SCENE_PERFORMANCE.equals(scene)) {
            label = R.string.scene_performance;
        } else if (SettingsRepository.SCENE_PRIVACY.equals(scene)) {
            label = R.string.scene_privacy;
        } else if (SettingsRepository.SCENE_RECALL_ONLY.equals(scene)) {
            label = R.string.scene_recall_only;
        } else if (SettingsRepository.SCENE_ELDER.equals(scene)) {
            label = R.string.scene_elder;
        } else {
            label = R.string.scene_standard;
        }
        binding.sceneValue.setText(label);
    }

    private void showSceneDialog(SettingsRepository settings) {
        String[] scenes = {
                SettingsRepository.SCENE_CUSTOM,
                SettingsRepository.SCENE_PERFORMANCE,
                SettingsRepository.SCENE_PRIVACY,
                SettingsRepository.SCENE_RECALL_ONLY,
                SettingsRepository.SCENE_ELDER
        };
        String[] labels = {
                getString(R.string.scene_standard),
                getString(R.string.scene_performance),
                getString(R.string.scene_privacy),
                getString(R.string.scene_recall_only),
                getString(R.string.scene_elder)
        };
        int checked = 0;
        String current = settings.getScenePreset();
        for (int i = 0; i < scenes.length; i++) {
            if (scenes[i].equals(current)) {
                checked = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_scene_dialog)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    boolean wasOnlyRecalled = settings.isOnlyRecalled();
                    settings.applyScenePreset(scenes[which]);
                    if (wasOnlyRecalled && !settings.isOnlyRecalled()
                            && App.get() != null && App.get().getCoordinator() != null) {
                        App.get().getCoordinator().flushPending();
                    }
                    updateScene(settings);
                    syncSwitches(settings);
                    dialog.dismiss();
                    Toast.makeText(requireContext(), R.string.settings_scene_applied,
                            Toast.LENGTH_SHORT).show();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void onPrivacyLockToggled(SettingsRepository settings, boolean checked) {
        if (!checked) {
            settings.setPrivacyLockEnabled(false);
            return;
        }
        if (settings.hasPrivacyPin()) {
            settings.setPrivacyLockEnabled(true);
            return;
        }
        EditText input = new EditText(requireContext());
        input.setHint(R.string.privacy_pin_hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.privacy_pin_set_title)
                .setMessage(R.string.privacy_pin_set_message)
                .setView(input)
                .setCancelable(false)
                .setNegativeButton(R.string.action_cancel, (dialog, which) -> {
                    if (binding != null) {
                        binding.switchPrivacyLock.setChecked(false);
                    }
                })
                .setPositiveButton(R.string.action_confirm, (dialog, which) -> {
                    String pin = input.getText().toString().trim();
                    if (!pin.matches("\\d{4,8}")) {
                        Toast.makeText(requireContext(), R.string.privacy_pin_invalid,
                                Toast.LENGTH_SHORT).show();
                        if (binding != null) {
                            binding.switchPrivacyLock.setChecked(false);
                        }
                        return;
                    }
                    settings.setPrivacyPin(pin);
                    settings.setPrivacyLockEnabled(true);
                    Toast.makeText(requireContext(), R.string.privacy_pin_saved,
                            Toast.LENGTH_SHORT).show();
                })
                .show();
    }

    private void showAutoStartGuide() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_autostart_title)
                .setMessage(getString(R.string.settings_autostart_message,
                        AutoStartHelper.manufacturerLabel()))
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.settings_autostart_open, (dialog, which) -> {
                    boolean opened = AutoStartHelper.openAutoStartSettings(requireContext());
                    if (!opened) {
                        Toast.makeText(requireContext(), R.string.settings_autostart_fallback,
                                Toast.LENGTH_LONG).show();
                    }
                })
                .show();
    }

    private void refreshRuleStatus() {
        App app = App.get();
        if (binding == null || app == null || app.getRuleSetRepository() == null
                || app.getIoExecutor() == null) {
            return;
        }
        RuleSetRepository ruleSetRepository = app.getRuleSetRepository();
        app.getIoExecutor().execute(() -> {
            RuleSetEntity active = ruleSetRepository.active();
            List<RuleSetEntity> all = ruleSetRepository.all();
            boolean due = app.getSettings() != null && app.getSettings().isRuleCheckDue();
            if (getActivity() == null) {
                return;
            }
            getActivity().runOnUiThread(() -> {
                if (binding == null || !isAdded() || active == null) {
                    return;
                }
                String text = getString(R.string.settings_rule_status, active.ver,
                        active.source, TimeFormat.format(requireContext(), active.appliedAt));
                if (due) {
                    text = text + "\n" + getString(R.string.settings_rule_check_due);
                }
                int rollbackTargets = 0;
                for (RuleSetEntity entity : all) {
                    if (!entity.ver.equals(active.ver)) {
                        rollbackTargets++;
                    }
                }
                if (rollbackTargets > 0) {
                    text = text + "\n" + getString(R.string.settings_rule_rollback_targets,
                            rollbackTargets);
                }
                binding.ruleStatusValue.setText(text);
            });
        });
    }

    private void importRulePack(Uri uri) {
        if (uri == null) {
            return;
        }
        App app = App.get();
        if (app == null || app.getRuleSetRepository() == null) {
            return;
        }
        Toast.makeText(requireContext(), R.string.settings_rule_importing, Toast.LENGTH_SHORT).show();
        app.getIoExecutor().execute(() -> {
            String error = null;
            String version = null;
            try (InputStream input = requireContext().getContentResolver().openInputStream(uri)) {
                if (input == null) {
                    throw new IllegalStateException("openInputStream failed");
                }
                byte[] bytes = readLimited(input, 1024 * 1024);
                RulePack pack = app.getRuleSetRepository().importSignedPack(bytes);
                version = pack.getVersionString();
                if (app.getCoordinator() != null) {
                    app.getCoordinator().reloadRules();
                }
                if (app.getSettings() != null) {
                    app.getSettings().setRuleCheckDue(false);
                }
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            String finalVersion = version;
            String finalError = error;
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    if (finalError == null) {
                        Toast.makeText(requireContext(),
                                getString(R.string.settings_rule_imported, finalVersion),
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(requireContext(),
                                getString(R.string.settings_rule_import_failed, finalError),
                                Toast.LENGTH_LONG).show();
                    }
                    refreshRuleStatus();
                });
            }
        });
    }

    private void rollbackRulePack() {
        App app = App.get();
        if (app == null || app.getRuleSetRepository() == null) {
            return;
        }
        app.getIoExecutor().execute(() -> {
            String ver = app.getRuleSetRepository().rollback();
            if (ver != null && app.getCoordinator() != null) {
                app.getCoordinator().reloadRules();
            }
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    Toast.makeText(requireContext(),
                            ver == null ? getString(R.string.settings_rule_rollback_none)
                                    : getString(R.string.settings_rule_rollback_done, ver),
                            Toast.LENGTH_SHORT).show();
                    refreshRuleStatus();
                });
            }
        });
    }

    private static byte[] readLimited(InputStream input, int maxBytes) throws java.io.IOException {
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int read;
        while ((read = input.read(buffer)) != -1) {
            total += read;
            if (total > maxBytes) {
                throw new java.io.IOException("rule pack too large");
            }
            output.write(buffer, 0, read);
        }
        return output.toByteArray();
    }

    private void updateRetention(SettingsRepository settings) {
        if (binding == null) {
            return;
        }
        int days = settings.getRetentionDays();
        binding.retentionValue.setText(days <= 0
                ? getString(R.string.settings_retention_forever)
                : getString(R.string.settings_retention_days, days));
    }

    private void updateQuota(SettingsRepository settings) {
        if (binding == null) {
            return;
        }
        long bytes = settings.getMaxMediaBytes();
        if (bytes <= 0) {
            binding.mediaQuotaValue.setText(R.string.settings_media_quota_unlimited);
        } else if (bytes == 200L * 1024 * 1024) {
            binding.mediaQuotaValue.setText(R.string.settings_media_quota_200);
        } else if (bytes == 500L * 1024 * 1024) {
            binding.mediaQuotaValue.setText(R.string.settings_media_quota_500);
        } else if (bytes == 1024L * 1024 * 1024) {
            binding.mediaQuotaValue.setText(R.string.settings_media_quota_1g);
        } else if (bytes == 2L * 1024 * 1024 * 1024) {
            binding.mediaQuotaValue.setText(R.string.settings_media_quota_2g);
        } else {
            binding.mediaQuotaValue.setText(Formatter.formatFileSize(requireContext(), bytes));
        }
    }

    private void updateTheme(SettingsRepository settings) {
        if (binding == null) {
            return;
        }
        int mode = settings.getThemeMode();
        if (mode == AppCompatDelegate.MODE_NIGHT_NO) {
            binding.themeValue.setText(R.string.settings_theme_light);
        } else if (mode == AppCompatDelegate.MODE_NIGHT_YES) {
            binding.themeValue.setText(R.string.settings_theme_dark);
        } else {
            binding.themeValue.setText(R.string.settings_theme_system);
        }
    }

    private void updateBlacklist(SettingsRepository settings) {
        if (binding == null) {
            return;
        }
        binding.blacklistValue.setText(getString(R.string.settings_blacklist_value,
                settings.getIgnoredConversations().size(),
                settings.getIgnoredSenders().size()));
    }

    private void showQuotaDialog(SettingsRepository settings) {
        long[] values = {
                200L * 1024 * 1024,
                500L * 1024 * 1024,
                1024L * 1024 * 1024,
                2L * 1024 * 1024 * 1024,
                0L
        };
        String[] labels = {
                getString(R.string.settings_media_quota_200),
                getString(R.string.settings_media_quota_500),
                getString(R.string.settings_media_quota_1g),
                getString(R.string.settings_media_quota_2g),
                getString(R.string.settings_media_quota_unlimited)
        };
        int checked = 2;
        long current = settings.getMaxMediaBytes();
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                checked = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_media_quota)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    settings.setMaxMediaBytes(values[which]);
                    updateQuota(settings);
                    dialog.dismiss();
                    MessageRepository repository = App.get() == null ? null : App.get().getRepository();
                    if (repository != null && values[which] > 0) {
                        App.get().getIoExecutor().execute(() ->
                                repository.pruneMediaToBytes(values[which]));
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void showThemeDialog(SettingsRepository settings) {
        int[] modes = {
                AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM,
                AppCompatDelegate.MODE_NIGHT_NO,
                AppCompatDelegate.MODE_NIGHT_YES
        };
        String[] labels = {
                getString(R.string.settings_theme_system),
                getString(R.string.settings_theme_light),
                getString(R.string.settings_theme_dark)
        };
        int checked = 0;
        int current = settings.getThemeMode();
        for (int i = 0; i < modes.length; i++) {
            if (modes[i] == current) {
                checked = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_theme_dialog)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    settings.setThemeMode(modes[which]);
                    AppCompatDelegate.setDefaultNightMode(modes[which]);
                    updateTheme(settings);
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void requestMediaAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            PermissionHelper.openMediaFileAccessSettings(requireContext());
        } else {
            mediaAccessLauncher.launch(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
    }

    private void clearBlacklist() {
        SettingsRepository settings = App.get() == null ? null : App.get().getSettings();
        if (settings == null) {
            return;
        }
        settings.clearBlacklist();
        updateBlacklist(settings);
        Toast.makeText(requireContext(), R.string.settings_blacklist_cleared, Toast.LENGTH_SHORT).show();
    }

    private void showBackupPasswordDialog() {
        EditText input = passwordInput(getString(R.string.backup_password_title));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.backup_password_title)
                .setMessage(R.string.backup_password_message)
                .setView(input)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.backup_password_confirm, (dialog, which) -> {
                    String password = input.getText().toString();
                    if (password.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.password_empty,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    pendingBackupPassword = password.toCharArray();
                    backupLauncher.launch(ExportManager.fileName("arbk"));
                })
                .show();
    }

    private void backupTo(Uri uri) {
        if (uri == null) {
            if (pendingBackupPassword != null) {
                Arrays.fill(pendingBackupPassword, '\0');
                pendingBackupPassword = null;
            }
            return;
        }
        if (pendingBackupPassword == null) {
            return;
        }
        char[] password = pendingBackupPassword;
        pendingBackupPassword = null;
        App app = App.get();
        if (app == null || app.getRepository() == null || app.getMediaStore() == null) {
            Arrays.fill(password, '\0');
            return;
        }
        Toast.makeText(requireContext(), R.string.backup_running, Toast.LENGTH_SHORT).show();
        app.getIoExecutor().execute(() -> {
            String error = null;
            try (OutputStream output = app.getContentResolver().openOutputStream(uri)) {
                if (output == null) {
                    throw new IllegalStateException("openOutputStream failed");
                }
                new BackupManager(app, app.getRepository(), app.getMediaStore())
                        .backup(output, password);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            String finalError = error;
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    Toast.makeText(requireContext(), finalError == null
                            ? getString(R.string.backup_done)
                            : getString(R.string.backup_failed, finalError),
                            finalError == null ? Toast.LENGTH_SHORT : Toast.LENGTH_LONG).show();
                });
            }
        });
    }

    private void showRestorePasswordDialog(Uri uri) {
        if (uri == null) {
            return;
        }
        EditText input = passwordInput(getString(R.string.restore_password_title));
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.restore_password_title)
                .setMessage(R.string.restore_password_message)
                .setView(input)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.restore_confirm, (dialog, which) -> {
                    String password = input.getText().toString();
                    if (password.isEmpty()) {
                        Toast.makeText(requireContext(), R.string.password_empty,
                                Toast.LENGTH_SHORT).show();
                        return;
                    }
                    restoreFrom(uri, password.toCharArray());
                })
                .show();
    }

    private void restoreFrom(Uri uri, char[] password) {
        App app = App.get();
        if (app == null || app.getRepository() == null || app.getMediaStore() == null) {
            Arrays.fill(password, '\0');
            return;
        }
        Toast.makeText(requireContext(), R.string.restore_running, Toast.LENGTH_SHORT).show();
        app.getIoExecutor().execute(() -> {
            int restored = -1;
            String error = null;
            try (InputStream input = app.getContentResolver().openInputStream(uri)) {
                if (input == null) {
                    throw new IllegalStateException("openInputStream failed");
                }
                restored = new BackupManager(app, app.getRepository(), app.getMediaStore())
                        .restore(input, password);
            } catch (Exception e) {
                error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
            }
            int finalRestored = restored;
            String finalError = error;
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    if (finalError == null) {
                        Toast.makeText(requireContext(),
                                getString(R.string.restore_done, finalRestored),
                                Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(requireContext(),
                                getString(R.string.restore_failed, finalError),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private EditText passwordInput(String hint) {
        EditText input = new EditText(requireContext());
        input.setHint(hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        int padding = (int) (24 * getResources().getDisplayMetrics().density);
        input.setPadding(padding, padding / 2, padding, 0);
        return input;
    }

    private void showExportDialog() {        String[] labels = {
                getString(R.string.export_format_txt),
                getString(R.string.export_format_html),
                getString(R.string.export_format_json)
        };
        String[] formats = {
                ExportManager.FORMAT_TXT,
                ExportManager.FORMAT_HTML,
                ExportManager.FORMAT_JSON
        };
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.export_dialog_title)
                .setItems(labels, (dialog, which) -> {
                    pendingExportFormat = formats[which];
                    exportLauncher.launch(ExportManager.fileName(formats[which]));
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void exportTo(android.net.Uri uri) {        if (uri == null || pendingExportFormat == null) {
            return;
        }
        String format = pendingExportFormat;
        pendingExportFormat = null;
        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null) {
            return;
        }
        Toast.makeText(requireContext(), R.string.export_running, Toast.LENGTH_SHORT).show();
        App.get().getIoExecutor().execute(() -> {
            String error = null;
            try (OutputStream output = requireContext().getContentResolver().openOutputStream(uri)) {
                if (output == null) {
                    throw new IllegalStateException("openOutputStream failed");
                }
                ExportManager.export(repository, format, output);
            } catch (Exception e) {
                error = e.getClass().getSimpleName();
            }
            String finalError = error;
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    if (finalError == null) {
                        Toast.makeText(requireContext(), R.string.export_done, Toast.LENGTH_SHORT).show();
                    } else {
                        Toast.makeText(requireContext(),
                                getString(R.string.export_failed, finalError),
                                Toast.LENGTH_LONG).show();
                    }
                });
            }
        });
    }

    private void showRetentionDialog(SettingsRepository settings) {
        int[] values = {7, 30, 90, 180, 0};
        String[] labels = {
                getString(R.string.settings_retention_7),
                getString(R.string.settings_retention_30),
                getString(R.string.settings_retention_90),
                getString(R.string.settings_retention_180),
                getString(R.string.settings_retention_0)
        };
        int current = settings.getRetentionDays();
        int checked = 2;
        for (int i = 0; i < values.length; i++) {
            if (values[i] == current) {
                checked = i;
                break;
            }
        }
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_retention_dialog)
                .setSingleChoiceItems(labels, checked, (dialog, which) -> {
                    settings.setRetentionDays(values[which]);
                    updateRetention(settings);
                    RetentionScheduler.schedule(requireContext(), values[which]);
                    dialog.dismiss();
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void confirmClear() {
        new MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.settings_clear_data_confirm_title)
                .setMessage(R.string.settings_clear_data_confirm_message)
                .setNegativeButton(R.string.action_cancel, null)
                .setPositiveButton(R.string.action_clear, (dialog, which) -> clearAll())
                .show();
    }

    private void clearAll() {
        App app = App.get();
        if (app == null || app.getRepository() == null || app.getIoExecutor() == null) {
            return;
        }
        app.getIoExecutor().execute(() -> {
            try {
                app.getRepository().clearAll();
            } catch (Exception ignored) {
                // 统计 LiveData 会反映实际结果，这里不额外上报。
            }
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (isAdded()) {
                        Toast.makeText(requireContext(), R.string.settings_clear_data_done,
                                Toast.LENGTH_SHORT).show();
                    }
                });
            }
        });
    }

    private void renderStats() {
        if (binding == null || !isAdded()) {
            return;
        }
        String size = Formatter.formatFileSize(requireContext(), mediaBytes);
        binding.statsValue.setText(getString(R.string.settings_stats_value,
                messageCount, recallCount, size));
    }

    private void refreshStatus() {
        if (binding == null || !isAdded()) {
            return;
        }
        Context context = requireContext();
        boolean notificationAccess = PermissionHelper.hasNotificationAccess(context);
        binding.statusNotificationAccess.setText(notificationAccess
                ? R.string.permission_enabled : R.string.permission_disabled);
        binding.statusNotificationAccess.setTextColor(ContextCompat.getColor(context,
                notificationAccess ? R.color.brand_secondary : R.color.recall_red));
        binding.btnNotificationAccess.setVisibility(notificationAccess ? View.GONE : View.VISIBLE);

        boolean accessibility = PermissionHelper.hasAccessibilityService(context);
        binding.statusAccessibility.setText(accessibility
                ? getString(R.string.permission_enabled)
                : getString(R.string.permission_disabled) + " ("
                + getString(R.string.permission_optional) + ")");
        binding.statusAccessibility.setTextColor(ContextCompat.getColor(context,
                accessibility ? R.color.brand_secondary : R.color.warning_amber));
        binding.btnAccessibility.setVisibility(accessibility ? View.GONE : View.VISIBLE);

        boolean canPost = PermissionHelper.canPostNotifications(context);
        binding.statusPostNotifications.setText(canPost
                ? R.string.permission_enabled : R.string.permission_disabled);
        binding.statusPostNotifications.setTextColor(ContextCompat.getColor(context,
                canPost ? R.color.brand_secondary : R.color.warning_amber));
        binding.btnPostNotifications.setVisibility(canPost ? View.GONE : View.VISIBLE);

        boolean mediaAccess = PermissionHelper.hasMediaFileAccess(context);
        binding.statusMediaAccess.setText(mediaAccess
                ? R.string.permission_enabled : R.string.permission_disabled);
        binding.statusMediaAccess.setTextColor(ContextCompat.getColor(context,
                mediaAccess ? R.color.brand_secondary : R.color.warning_amber));
        binding.btnMediaAccess.setVisibility(mediaAccess ? View.GONE : View.VISIBLE);

        App app = App.get();
        if (app != null) {
            binding.listenerStatus.setText(getString(R.string.settings_listener_status,
                    getString(app.isListenerConnected()
                            ? R.string.settings_listener_connected
                            : R.string.settings_listener_disconnected)));
            long lastCapture = app.getLastCaptureAt();
            binding.lastCapture.setText(getString(R.string.settings_last_capture,
                    lastCapture > 0 ? TimeFormat.format(context, lastCapture)
                            : getString(R.string.settings_never)));
        }
    }

    private void disableAll() {
        if (binding == null) {
            return;
        }
        binding.switchCapture.setEnabled(false);
        binding.switchIgnoreSelf.setEnabled(false);
        binding.switchIgnoreGroupSystem.setEnabled(false);
        binding.switchMedia.setEnabled(false);
        binding.switchAlerts.setEnabled(false);
        binding.switchRemovalSuspects.setEnabled(false);
        binding.switchMediaScan.setEnabled(false);
        binding.switchOnlyRecalled.setEnabled(false);
        binding.btnClear.setEnabled(false);
        binding.rowRetention.setEnabled(false);
    }
}
