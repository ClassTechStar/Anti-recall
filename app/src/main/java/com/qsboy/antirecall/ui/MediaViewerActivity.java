/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.View;
import android.widget.Toast;

import androidx.annotation.Nullable;
import androidx.core.content.FileProvider;

import com.qsboy.antirecall.BuildConfig;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.databinding.ActivityMediaViewerBinding;

import java.io.File;

public class MediaViewerActivity extends BaseActivity {

    private static final String EXTRA_PATH = "media_path";
    private static final String EXTRA_MIME = "media_mime";
    private static final String EXTRA_KIND = "media_kind";
    private static final String EXTRA_TITLE = "media_title";

    private ActivityMediaViewerBinding binding;
    private String path;
    private String mime;

    public static void start(Context context, String path, String mime, String kind, String title) {
        Intent intent = new Intent(context, MediaViewerActivity.class);
        intent.putExtra(EXTRA_PATH, path);
        intent.putExtra(EXTRA_MIME, mime);
        intent.putExtra(EXTRA_KIND, kind);
        intent.putExtra(EXTRA_TITLE, title);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityMediaViewerBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applySystemBarInsets(binding.getRoot());
        setSupportActionBar(binding.toolbar);
        binding.toolbar.setNavigationOnClickListener(view -> finish());

        path = getIntent().getStringExtra(EXTRA_PATH);
        mime = getIntent().getStringExtra(EXTRA_MIME);
        String kind = getIntent().getStringExtra(EXTRA_KIND);
        String title = getIntent().getStringExtra(EXTRA_TITLE);
        if (!TextUtils.isEmpty(title)) {
            binding.toolbar.setTitle(title);
        }

        File file = path == null ? null : new File(path);
        if (file == null || !file.isFile()) {
            binding.placeholder.setText(R.string.media_missing_file);
            binding.placeholder.setVisibility(View.VISIBLE);
            binding.btnOpen.setEnabled(false);
            binding.btnShare.setEnabled(false);
            return;
        }
        if (MediaThumbnailLoader.isImage(path, mime)) {
            MediaThumbnailLoader.get().loadFull(binding.image, path);
        } else {
            binding.placeholder.setText(placeholderFor(kind));
            binding.placeholder.setVisibility(View.VISIBLE);
        }

        binding.btnOpen.setOnClickListener(view -> open());
        binding.btnShare.setOnClickListener(view -> share());
    }

    private String placeholderFor(String kind) {
        if ("VIDEO".equals(kind)) {
            return getString(R.string.media_kind_video);
        }
        if ("VOICE".equals(kind)) {
            return getString(R.string.media_kind_voice);
        }
        return getString(R.string.media_kind_file);
    }

    private void open() {
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            Uri uri = uriForFile();
            intent.setDataAndType(uri, mime == null ? "*/*" : mime);
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(intent);
        } catch (Exception e) {
            Toast.makeText(this, R.string.media_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private void share() {
        try {
            Intent intent = new Intent(Intent.ACTION_SEND);
            intent.setType(mime == null ? "*/*" : mime);
            intent.putExtra(Intent.EXTRA_STREAM, uriForFile());
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            startActivity(Intent.createChooser(intent, getString(R.string.media_share_title)));
        } catch (Exception e) {
            Toast.makeText(this, R.string.media_open_failed, Toast.LENGTH_SHORT).show();
        }
    }

    private Uri uriForFile() {
        return FileProvider.getUriForFile(this,
                BuildConfig.APPLICATION_ID + ".fileprovider", new File(path));
    }
}
