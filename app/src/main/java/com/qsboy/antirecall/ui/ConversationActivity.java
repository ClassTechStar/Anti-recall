/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.text.TextUtils;
import android.view.Menu;
import android.view.MenuItem;
import android.view.View;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.qsboy.antirecall.App;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.SettingsRepository;
import com.qsboy.antirecall.data.entity.ConversationEntity;
import com.qsboy.antirecall.data.model.MessageRow;
import com.qsboy.antirecall.databinding.ActivityConversationBinding;
import com.qsboy.antirecall.media.MediaStoreHelper;
import com.qsboy.antirecall.ui.adapter.MessageAdapter;

import java.util.List;

public class ConversationActivity extends BaseActivity {

    private static final String EXTRA_CONVERSATION_ID = "conversation_id";
    private static final String EXTRA_TITLE = "conversation_title";
    private static final String EXTRA_MESSAGE_ID = "highlight_message_id";

    private ActivityConversationBinding binding;
    private MessageAdapter adapter;
    private long highlightMessageId;
    private long conversationId;
    private String conversationKey;
    private long pendingMediaMessageId;

    private final ActivityResultLauncher<String> mediaPicker =
            registerForActivityResult(new ActivityResultContracts.GetContent(), this::onMediaPicked);

    public static void start(Context context, long conversationId, String title,
                             long highlightMessageId) {
        Intent intent = new Intent(context, ConversationActivity.class);
        intent.putExtra(EXTRA_CONVERSATION_ID, conversationId);
        intent.putExtra(EXTRA_TITLE, title);
        intent.putExtra(EXTRA_MESSAGE_ID, highlightMessageId);
        context.startActivity(intent);
    }

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivityConversationBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applySystemBarInsets(binding.getRoot());
        setSupportActionBar(binding.toolbar);
        binding.toolbar.setNavigationOnClickListener(view -> finish());

        String title = getIntent().getStringExtra(EXTRA_TITLE);
        String displayTitle = TextUtils.isEmpty(title)
                ? getString(R.string.conversation_untitled) : title;
        // AppCompat 会在 onPostCreate 用 Activity label 覆盖 Toolbar 标题，这里同步设置 Activity 标题。
        setTitle(displayTitle);
        binding.toolbar.setTitle(displayTitle);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle(displayTitle);
        }
        highlightMessageId = getIntent().getLongExtra(EXTRA_MESSAGE_ID, 0L);

        binding.recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new MessageAdapter(this::showMessageActions);
        binding.recycler.setAdapter(adapter);

        conversationId = getIntent().getLongExtra(EXTRA_CONVERSATION_ID, -1L);
        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null || conversationId <= 0) {
            showEmpty(true);
            return;
        }
        repository.observeMessages(conversationId).observe(this, rows -> {
            adapter.submitList(rows);
            showEmpty(rows == null || rows.isEmpty());
            scrollToHighlight(rows);
        });
        App.get().getIoExecutor().execute(() -> {
            ConversationEntity conversation = repository.findConversation(conversationId);
            if (conversation != null && !isFinishing()) {
                conversationKey = conversation.convKey;
                runOnUiThread(this::invalidateOptionsMenu);
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.menu_conversation, menu);
        return true;
    }

    @Override
    public boolean onPrepareOptionsMenu(Menu menu) {
        MenuItem item = menu.findItem(R.id.action_block_conversation);
        if (item != null) {
            boolean ignored = App.get() != null && App.get().getSettings() != null
                    && App.get().getSettings().isConversationIgnored(conversationKey);
            item.setTitle(ignored
                    ? R.string.menu_unblock_conversation : R.string.menu_block_conversation);
        }
        return super.onPrepareOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_block_conversation) {
            toggleConversationBlock();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void toggleConversationBlock() {
        App app = App.get();
        if (app == null || app.getSettings() == null || conversationKey == null) {
            return;
        }
        SettingsRepository settings = app.getSettings();
        boolean ignored = settings.isConversationIgnored(conversationKey);
        settings.setConversationIgnored(conversationKey, !ignored);
        invalidateOptionsMenu();
        Toast.makeText(this, ignored
                ? R.string.toast_conversation_unblocked : R.string.toast_conversation_blocked,
                Toast.LENGTH_SHORT).show();
    }

    private void scrollToHighlight(List<MessageRow> rows) {
        if (highlightMessageId <= 0 || rows == null) {
            return;
        }
        int position = -1;
        for (int i = 0; i < rows.size(); i++) {
            if (rows.get(i).id == highlightMessageId) {
                position = i;
                break;
            }
        }
        if (position < 0) {
            return;
        }
        final int target = position;
        highlightMessageId = 0L;
        binding.recycler.post(() -> {
            RecyclerView.LayoutManager manager = binding.recycler.getLayoutManager();
            if (manager instanceof LinearLayoutManager) {
                ((LinearLayoutManager) manager).scrollToPositionWithOffset(target, 120);
            }
        });
    }

    private void copyMessage(MessageRow row) {
        String text = MessageText.display(this, row.kind, row.text);
        ClipboardManager manager = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (manager != null) {
            manager.setPrimaryClip(ClipData.newPlainText("message", text));
            Toast.makeText(this, R.string.action_copied, Toast.LENGTH_SHORT).show();
        }
    }

    private void showMessageActions(MessageRow row) {
        String[] actions;
        boolean senderIgnored = App.get() != null && App.get().getSettings() != null
                && App.get().getSettings().isSenderIgnored(row.senderKey);
        actions = new String[]{
                getString(R.string.action_copy),
                getString(R.string.message_action_associate_media),
                getString(senderIgnored
                        ? R.string.message_action_unblock_sender
                        : R.string.message_action_block_sender)
        };
        new MaterialAlertDialogBuilder(this)
                .setTitle(MessageText.display(this, row.kind, row.text))
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        copyMessage(row);
                    } else if (which == 1) {
                        pendingMediaMessageId = row.id;
                        mediaPicker.launch("*/*");
                    } else {
                        toggleSenderBlock(row, senderIgnored);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void toggleSenderBlock(MessageRow row, boolean ignored) {
        App app = App.get();
        if (app == null || app.getSettings() == null) {
            return;
        }
        if (row.senderKey == null || row.senderKey.isEmpty()) {
            Toast.makeText(this, R.string.toast_no_sender, Toast.LENGTH_SHORT).show();
            return;
        }
        app.getSettings().setSenderIgnored(row.senderKey, !ignored);
        Toast.makeText(this, ignored
                ? R.string.toast_sender_unblocked : R.string.toast_sender_blocked,
                Toast.LENGTH_SHORT).show();
    }

    private void onMediaPicked(Uri uri) {
        if (uri == null || pendingMediaMessageId <= 0) {
            return;
        }
        long messageId = pendingMediaMessageId;
        pendingMediaMessageId = 0L;
        App app = App.get();
        if (app == null || app.getMediaStore() == null || app.getRepository() == null) {
            return;
        }
        app.getIoExecutor().execute(() -> {
            MediaStoreHelper.SavedMedia saved = app.getMediaStore().saveRef(uri.toString(), null);
            boolean attached = false;
            if (saved != null) {
                attached = app.getRepository().attachMedia(messageId, saved,
                        kindForMime(saved.getMime()), "IMPORT");
            }
            boolean success = attached;
            runOnUiThread(() -> {
                if (!isFinishing()) {
                    Toast.makeText(this, success
                            ? R.string.toast_media_attached : R.string.toast_media_failed,
                            Toast.LENGTH_SHORT).show();
                }
            });
        });
    }

    private static String kindForMime(String mime) {
        if (mime == null) {
            return "FILE";
        }
        String value = mime.toLowerCase(java.util.Locale.ROOT);
        if (value.startsWith("image/")) {
            return "IMAGE";
        }
        if (value.startsWith("video/")) {
            return "VIDEO";
        }
        if (value.startsWith("audio/")) {
            return "VOICE";
        }
        return "FILE";
    }

    private void showEmpty(boolean empty) {
        binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }
}
