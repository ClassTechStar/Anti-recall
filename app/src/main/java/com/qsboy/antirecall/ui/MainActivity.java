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
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;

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

        App app = App.get();
        if (app == null || app.getInitError() != null) {
            showInitError(app == null
                    ? new IllegalStateException("application not initialized")
                    : app.getInitError());
            return;
        }
        refreshPermissionBanner();
        requestNotificationPermissionIfNeeded();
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
