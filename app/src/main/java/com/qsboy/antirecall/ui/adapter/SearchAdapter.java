/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.model.SearchRow;
import com.qsboy.antirecall.databinding.ItemSearchBinding;
import com.qsboy.antirecall.ui.MessageText;
import com.qsboy.antirecall.ui.TimeFormat;

import java.util.Objects;

public class SearchAdapter extends ListAdapter<SearchRow, SearchAdapter.Holder> {

    public interface Listener {
        void onClick(SearchRow row);
    }

    private static final DiffUtil.ItemCallback<SearchRow> DIFF =
            new DiffUtil.ItemCallback<SearchRow>() {
                @Override
                public boolean areItemsTheSame(@NonNull SearchRow oldItem, @NonNull SearchRow newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull SearchRow oldItem, @NonNull SearchRow newItem) {
                    return oldItem.id == newItem.id
                            && Objects.equals(oldItem.text, newItem.text)
                            && Objects.equals(oldItem.recallId, newItem.recallId);
                }
            };

    private final Listener listener;

    public SearchAdapter(Listener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemSearchBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position));
    }

    final class Holder extends RecyclerView.ViewHolder {

        private final ItemSearchBinding binding;

        Holder(ItemSearchBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(SearchRow row) {
            Context context = binding.getRoot().getContext();
            binding.conversation.setText(row.conversationTitle == null
                    ? context.getString(R.string.conversation_untitled) : row.conversationTitle);
            binding.time.setText(TimeFormat.format(context, row.timestamp));
            binding.sender.setText(row.senderName == null || row.senderName.trim().isEmpty()
                    ? context.getString(R.string.message_sender_unknown) : row.senderName);
            binding.body.setText(MessageText.display(context, row.kind, row.text));
            binding.recallChip.setVisibility(row.recallId == null ? View.GONE : View.VISIBLE);
            binding.getRoot().setOnClickListener(view -> {
                if (listener != null) {
                    listener.onClick(row);
                }
            });
        }
    }
}
