/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.qsboy.antirecall.App;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.model.ConversationRow;
import com.qsboy.antirecall.databinding.FragmentListBinding;
import com.qsboy.antirecall.ui.adapter.ConversationAdapter;

public class ConversationListFragment extends Fragment {

    private FragmentListBinding binding;
    private ConversationAdapter adapter;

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
        binding.empty.setText(R.string.empty_conversations);
        binding.recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new ConversationAdapter(this::openConversation);
        binding.recycler.setAdapter(adapter);

        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null) {
            showEmpty(true);
            return;
        }
        repository.observeConversations().observe(getViewLifecycleOwner(), rows -> {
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

    private void openConversation(ConversationRow row) {
        ConversationActivity.start(requireContext(), row.id, row.title, 0L);
    }

    private void showEmpty(boolean empty) {
        if (binding == null) {
            return;
        }
        binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }
}
