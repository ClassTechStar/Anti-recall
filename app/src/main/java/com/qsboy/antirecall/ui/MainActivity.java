/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.Manifest;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.tabs.TabLayoutMediator;
import com.qsboy.antirecall.App;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.databinding.ActivityMainBinding;
import com.qsboy.antirecall.util.PermissionHelper;

public class MainActivity extends BaseActivity {

    private ActivityMainBinding binding;

    private final ActivityResultLauncher<String> notificationPermissionLauncher =
            registerForActivityResult(new ActivityResultContracts.RequestPermission(),
                    granted -> refreshPermissionBanner());

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMainBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applySystemBarInsets(binding.getRoot());
        setSupportActionBar(binding.toolbar);

        binding.pager.setAdapter(new MainPagerAdapter(this));
        new TabLayoutMediator(binding.tabs, binding.pager, (tab, position) -> {
            switch (position) {
                case 1:
                    tab.setText(R.string.tab_recalls);
                    break;
                case 2:
                    tab.setText(R.string.tab_media);
                    break;
                case 3:
                    tab.setText(R.string.tab_settings);
                    break;
                case 0:
                default:
                    tab.setText(R.string.tab_conversations);
                    break;
            }
        }).attach();

        binding.btnPermissionBanner.setOnClickListener(view ->
                PermissionHelper.openNotificationAccess(this));
        selectPageFromIntent(getIntent());

        App app = App.get();
        if (app == null || app.getInitError() != null) {
            showInitError(app == null
                    ? new IllegalStateException("application not initialized")
                    : app.getInitError());
            return;
        }
        SettingsRepository settings = app.getSettings();
        if (settings != null && settings.isPrivacyLockEnabled() && settings.hasPrivacyPin()
                && !PrivacyGate.isUnlocked()) {
            binding.pager.setVisibility(View.INVISIBLE);
            showPrivacyLockDialog(settings, app);
            return;
        }
        PrivacyGate.unlock();
        startAfterUnlock(app, settings);
    }

    private void startAfterUnlock(App app, SettingsRepository settings) {
        binding.pager.setVisibility(View.VISIBLE);
        refreshPermissionBanner();
        requestNotificationPermissionIfNeeded();
        observeRecallBadge(app);
        maybeShowOnboarding(settings);
    }

    private void observeRecallBadge(App app) {
        if (app.getRepository() == null) {
            return;
        }
        app.getRepository().observeRecallCount().observe(this, count -> {
            if (binding == null) {
                return;
            }
            com.google.android.material.tabs.TabLayout.Tab tab = binding.tabs.getTabAt(1);
            if (tab == null) {
                return;
            }
            int value = count == null ? 0 : count;
            if (value > 0) {
                com.google.android.material.badge.BadgeDrawable badge = tab.getOrCreateBadge();
                badge.setNumber(value);
            } else {
                tab.removeBadge();
            }
        });
    }

    private void showPrivacyLockDialog(SettingsRepository settings, App app) {
        EditText input = new EditText(this);
        input.setHint(R.string.privacy_pin_hint);
        input.setSingleLine(true);
        input.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD);
        androidx.appcompat.app.AlertDialog dialog = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.privacy_lock_title)
                .setView(input)
                .setCancelable(false)
                .setNegativeButton(R.string.privacy_lock_exit, (d, which) -> finish())
                .setPositiveButton(R.string.privacy_lock_submit, null)
                .create();
        dialog.setOnShowListener(d -> dialog.getButton(
                androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String pin = input.getText().toString().trim();
            if (settings.verifyPrivacyPin(pin)) {
                PrivacyGate.unlock();
                dialog.dismiss();
                startAfterUnlock(app, settings);
            } else {
                input.setText("");
                Toast.makeText(this, R.string.privacy_lock_wrong, Toast.LENGTH_SHORT).show();
            }
        }));
        dialog.show();
    }

    private void maybeShowOnboarding(SettingsRepository settings) {
        if (settings == null || settings.isOnboardingDone()) {
            return;
        }
        settings.setOnboardingDone(true);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.onboarding_title_1)
                .setMessage(R.string.onboarding_message_1)
                .setCancelable(false)
                .setNegativeButton(R.string.onboarding_later, (d, which) -> showOnboardingStep2())
                .setPositiveButton(R.string.onboarding_open_settings, (d, which) -> {
                    PermissionHelper.openNotificationAccess(this);
                    showOnboardingStep2();
                })
                .show();
    }

    private void showOnboardingStep2() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.onboarding_title_2)
                .setMessage(R.string.onboarding_message_2)
                .setCancelable(false)
                .setNegativeButton(R.string.onboarding_later, (d, which) -> showOnboardingStep3())
                .setPositiveButton(R.string.onboarding_open_settings, (d, which) -> {
                    com.qsboy.antirecall.util.AutoStartHelper.openAutoStartSettings(this);
                    showOnboardingStep3();
                })
                .show();
    }

    private void showOnboardingStep3() {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.onboarding_title_3)
                .setMessage(R.string.onboarding_message_3)
                .setCancelable(false)
                .setPositiveButton(R.string.onboarding_done, null)
                .show();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        selectPageFromIntent(intent);
    }

    private void selectPageFromIntent(Intent intent) {
        if (binding == null || intent == null) {
            return;
        }
        int page = intent.getIntExtra(
                com.qsboy.antirecall.capture.CaptureNotifications.EXTRA_TARGET_PAGE, -1);
        if (page >= 0 && page <= 3) {
            binding.pager.setCurrentItem(page, false);
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshPermissionBanner();
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_main, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_search) {
            startActivity(new Intent(this, SearchActivity.class));
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showInitError(Throwable error) {
        binding.pager.setVisibility(View.GONE);
        binding.tabs.setVisibility(View.GONE);
        binding.permissionBanner.setVisibility(View.GONE);
        new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.error_db_init_title)
                .setMessage(getString(R.string.error_db_init_message,
                        error.getClass().getSimpleName()))
                .setCancelable(false)
                .setPositiveButton(R.string.action_exit, (dialog, which) -> finish())
                .show();
    }

    private void refreshPermissionBanner() {
        if (binding == null) {
            return;
        }
        boolean missing = !PermissionHelper.hasNotificationAccess(this);
        binding.permissionBanner.setVisibility(missing ? View.VISIBLE : View.GONE);
    }

    private void requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU
                || PermissionHelper.canPostNotifications(this)) {
            return;
        }
        SettingsRepository settings = App.get().getSettings();
        if (settings == null || settings.wasNotificationPermissionAsked()) {
            return;
        }
        settings.markNotificationPermissionAsked();
        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS);
    }
}
