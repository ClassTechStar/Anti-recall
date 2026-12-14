/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.recyclerview.widget.LinearLayoutManager;

import com.qsboy.antirecall.App;
import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.MessageRepository;
import com.qsboy.antirecall.data.model.SearchRow;
import com.qsboy.antirecall.databinding.ActivitySearchBinding;
import com.qsboy.antirecall.ui.adapter.SearchAdapter;

import java.util.Collections;
import java.util.List;

public class SearchActivity extends BaseActivity {

    private static final long DEBOUNCE_MS = 220L;

    private ActivitySearchBinding binding;
    private SearchAdapter adapter;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Runnable pendingSearch;
    private int searchToken;
    private String filter = "all";

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        binding = ActivitySearchBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applySystemBarInsets(binding.getRoot());
        setSupportActionBar(binding.toolbar);
        binding.toolbar.setNavigationOnClickListener(view -> finish());

        binding.recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new SearchAdapter(this::openResult);
        binding.recycler.setAdapter(adapter);

        binding.searchInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                scheduleSearch();
            }
        });
        binding.filterGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.contains(R.id.chipMedia)) {
                filter = "media";
            } else if (checkedIds.contains(R.id.chipRecall)) {
                filter = "recall";
            } else {
                filter = "all";
            }
            scheduleSearch();
        });

        binding.searchInput.requestFocus();
        scheduleSearch();
    }

    private void scheduleSearch() {
        if (pendingSearch != null) {
            handler.removeCallbacks(pendingSearch);
        }
        pendingSearch = this::performSearch;
        handler.postDelayed(pendingSearch, DEBOUNCE_MS);
    }

    private void performSearch() {
        MessageRepository repository = App.get() == null ? null : App.get().getRepository();
        if (repository == null) {
            showEmpty(true);
            return;
        }
        String query = binding.searchInput.getText() == null
                ? "" : binding.searchInput.getText().toString();
        String currentFilter = filter;
        int token = ++searchToken;
        App.get().getIoExecutor().execute(() -> {
            List<SearchRow> rows;
            try {
                rows = repository.search(query, currentFilter, 200);
            } catch (Exception e) {
                rows = Collections.emptyList();
            }
            List<SearchRow> result = rows;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || token != searchToken) {
                    return;
                }
                adapter.submitList(result);
                showEmpty(result.isEmpty());
            });
        });
    }

    private void openResult(SearchRow row) {
        ConversationActivity.start(this, row.conversationId, row.conversationTitle, row.id);
    }

    private void showEmpty(boolean empty) {
        binding.empty.setVisibility(empty ? View.VISIBLE : View.GONE);
        binding.recycler.setVisibility(empty ? View.GONE : View.VISIBLE);
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        if (pendingSearch != null) {
            handler.removeCallbacks(pendingSearch);
        }
    }
}
