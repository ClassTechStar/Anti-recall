/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.qsboy.antirecall.App;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.model.RecallRow;
import com.qsboy.antirecall.databinding.FragmentListBinding;
import com.qsboy.antirecall.ui.adapter.RecallAdapter;

public class RecallListFragment extends Fragment {

    private FragmentListBinding binding;
    private RecallAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentListBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.empty.setText(R.string.empty_recalls);
        binding.recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new RecallAdapter(new RecallAdapter.Listener() {
            @Override
            public void onClick(RecallRow row) {
                ConversationActivity.start(requireContext(), row.conversationId,
                        row.conversationTitle, row.messageId);
            }

            @Override
            public void onLongClick(RecallRow row) {
                showActions(row);
            }
        });
        binding.recycler.setAdapter(adapter);

        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null) {
            showEmpty(true);
            return;
        }
        repository.observeRecalls().observe(getViewLifecycleOwner(), rows -> {
            adapter.submitList(rows);
            showEmpty(rows == null || rows.isEmpty());
        });
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        binding = null;
        adapter = null;
    }

    private void showActions(RecallRow row) {
        boolean canMark = !"FALSE_POSITIVE".equals(row.status);
        String[] actions = canMark
                ? new String[]{getString(R.string.action_copy),
                getString(R.string.recall_mark_false_positive)}
                : new String[]{getString(R.string.action_copy)};
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle(MessageText.display(requireContext(), row.kind, row.text))
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        copy(row);
                    } else if (which == 1) {
                        markFalsePositive(row);
                    }
                })
                .setNegativeButton(R.string.action_cancel, null)
                .show();
    }

    private void markFalsePositive(RecallRow row) {
        App app = App.get();
        if (app == null || app.getRepository() == null || app.getIoExecutor() == null) {
            return;
        }
        app.getIoExecutor().execute(() -> {
            boolean ok = app.getRepository().markRecallFalsePositiveByMessageId(row.messageId);
            if (ok && app.getCoordinator() != null) {
                app.getCoordinator().refreshRecallThreshold();
            }
            int threshold = Math.round((app.getSettings() == null
                    ? 0.8f : app.getSettings().getRecallThreshold()) * 100);
            if (getActivity() != null) {
                getActivity().runOnUiThread(() -> {
                    if (!isAdded()) {
                        return;
                    }
                    Toast.makeText(requireContext(), ok
                                    ? getString(R.string.recall_false_positive_done, threshold)
                                    : getString(R.string.recall_false_positive_failed),
                            Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void copy(RecallRow row) {
        Context context = requireContext();
        String text = MessageText.display(context, row.kind, row.text);
        ClipboardManager manager = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        if (manager != null) {
            manager.setPrimaryClip(ClipData.newPlainText("recall", text));
            Toast.makeText(context, R.string.action_copied, Toast.LENGTH_SHORT).show();
        }
    }

    private void showEmpty(boolean empty) {
        if (binding == null) {
            return;
        }
        binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }
}
