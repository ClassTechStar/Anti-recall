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
import androidx.recyclerview.widget.GridLayoutManager;

import com.qsboy.antirecall.App;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.model.MediaRow;
import com.qsboy.antirecall.databinding.FragmentMediaGridBinding;
import com.qsboy.antirecall.ui.adapter.MediaAdapter;

public class MediaGalleryFragment extends Fragment {

    private FragmentMediaGridBinding binding;
    private MediaAdapter adapter;

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        binding = FragmentMediaGridBinding.inflate(inflater, container, false);
        return binding.getRoot();
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.recycler.setLayoutManager(new GridLayoutManager(requireContext(), 3));
        adapter = new MediaAdapter(this::openViewer);
        binding.recycler.setAdapter(adapter);

        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null) {
            showEmpty(true);
            return;
        }
        repository.observeGallery().observe(getViewLifecycleOwner(), rows -> {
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

    private void openViewer(MediaRow row) {
        MediaViewerActivity.start(requireContext(), row.localPath, row.mime, row.kind,
                row.conversationTitle);
    }

    private void showEmpty(boolean empty) {
        if (binding == null) {
            return;
        }
        binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }
}
