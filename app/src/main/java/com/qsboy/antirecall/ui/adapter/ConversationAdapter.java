/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui.adapter;

import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.model.ConversationRow;
import com.qsboy.antirecall.databinding.ItemConversationBinding;
import com.qsboy.antirecall.ui.MessageText;
import com.qsboy.antirecall.ui.TimeFormat;

import java.util.Locale;
import java.util.Objects;

public class ConversationAdapter extends ListAdapter<ConversationRow, ConversationAdapter.Holder> {

    public interface OnConversationClickListener {
        void onClick(ConversationRow row);
    }

    private static final DiffUtil.ItemCallback<ConversationRow> DIFF =
            new DiffUtil.ItemCallback<ConversationRow>() {
                @Override
                public boolean areItemsTheSame(@NonNull ConversationRow oldItem,
                                               @NonNull ConversationRow newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull ConversationRow oldItem,
                                                  @NonNull ConversationRow newItem) {
                    return oldItem.id == newItem.id
                            && oldItem.lastMessageAt == newItem.lastMessageAt
                            && oldItem.recallCount == newItem.recallCount
                            && Objects.equals(oldItem.title, newItem.title)
                            && Objects.equals(oldItem.lastText, newItem.lastText)
                            && Objects.equals(oldItem.lastKind, newItem.lastKind)
                            && Objects.equals(oldItem.type, newItem.type);
                }
            };

    private final OnConversationClickListener listener;

    public ConversationAdapter(OnConversationClickListener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemConversationBinding binding = ItemConversationBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new Holder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position));
    }

    final class Holder extends RecyclerView.ViewHolder {

        private final ItemConversationBinding binding;

        Holder(ItemConversationBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(ConversationRow row) {
            String title = row.title == null || row.title.trim().isEmpty()
                    ? binding.getRoot().getContext().getString(R.string.conversation_untitled)
                    : row.title;
            binding.title.setText(title);
            binding.avatar.setText(firstCharacter(title));
            binding.time.setText(TimeFormat.format(binding.getRoot().getContext(), row.lastMessageAt));

            String preview;
            if ((row.lastText == null || row.lastText.trim().isEmpty())
                    && (row.lastKind == null || row.lastKind.isEmpty())) {
                preview = binding.getRoot().getContext().getString(R.string.conversation_no_message);
            } else {
                preview = MessageText.preview(binding.getRoot().getContext(), row.lastKind, row.lastText);
            }
            binding.preview.setText(preview);

            String channel = MessageText.channel(binding.getRoot().getContext(), row.packageName)
                    + " · " + MessageText.conversationType(binding.getRoot().getContext(), row.type);
            binding.channel.setText(channel);

            if (row.recallCount > 0) {
                binding.recallBadge.setVisibility(android.view.View.VISIBLE);
                binding.recallBadge.setText(binding.getRoot().getContext()
                        .getString(R.string.conversation_recall_count, row.recallCount));
            } else {
                binding.recallBadge.setVisibility(android.view.View.GONE);
            }

            binding.getRoot().setOnClickListener(view -> {
                if (listener != null) {
                    listener.onClick(row);
                }
            });
        }

        private String firstCharacter(String value) {
            if (value.isEmpty()) {
                return "?";
            }
            int codePoint = value.codePointAt(0);
            return new String(Character.toChars(codePoint)).toUpperCase(Locale.getDefault());
        }
    }
}
