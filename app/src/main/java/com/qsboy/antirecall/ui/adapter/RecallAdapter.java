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
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.model.RecallRow;
import com.qsboy.antirecall.databinding.ItemRecallBinding;
import com.qsboy.antirecall.ui.MessageText;
import com.qsboy.antirecall.ui.TimeFormat;

import java.util.Objects;

public class RecallAdapter extends ListAdapter<RecallRow, RecallAdapter.Holder> {

    public interface Listener {
        void onClick(RecallRow row);

        default void onLongClick(RecallRow row) {
        }
    }

    private static final DiffUtil.ItemCallback<RecallRow> DIFF =
            new DiffUtil.ItemCallback<RecallRow>() {
                @Override
                public boolean areItemsTheSame(@NonNull RecallRow oldItem, @NonNull RecallRow newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull RecallRow oldItem, @NonNull RecallRow newItem) {
                    return oldItem.id == newItem.id
                            && Objects.equals(oldItem.status, newItem.status)
                            && oldItem.confidence == newItem.confidence
                            && Objects.equals(oldItem.text, newItem.text);
                }
            };

    private final Listener listener;

    public RecallAdapter(Listener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemRecallBinding binding = ItemRecallBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new Holder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position));
    }

    final class Holder extends RecyclerView.ViewHolder {

        private final ItemRecallBinding binding;

        Holder(ItemRecallBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(RecallRow row) {
            Context context = binding.getRoot().getContext();
            binding.conversation.setText(row.conversationTitle == null
                    ? context.getString(R.string.conversation_untitled) : row.conversationTitle);

            String sender = row.senderName == null || row.senderName.trim().isEmpty()
                    ? context.getString(R.string.message_sender_unknown) : row.senderName;
            binding.sender.setText(sender);

            boolean falsePositive = "FALSE_POSITIVE".equals(row.status);
            boolean suspected = !"RECALLED".equals(row.status) && !falsePositive;
            binding.statusChip.setText(falsePositive
                    ? context.getString(R.string.recall_status_false_positive)
                    : suspected
                    ? context.getString(R.string.recall_status_suspected)
                    : context.getString(R.string.recall_status_recalled));
            binding.statusChip.setBackgroundResource(suspected || falsePositive
                    ? R.drawable.bg_chip_suspected : R.drawable.bg_chip_recall);
            binding.statusChip.setTextColor(ContextCompat.getColor(context,
                    suspected || falsePositive ? R.color.warning_amber : R.color.recall_red));

            binding.body.setText(MessageText.display(context, row.kind, row.text));

            String footer = context.getString(R.string.recall_original_time,
                    TimeFormat.format(context, row.timestamp))
                    + " · " + context.getString(R.string.recall_recalled_time,
                    TimeFormat.format(context, row.recalledAt))
                    + " · " + context.getString(R.string.recall_confidence,
                    Math.round(row.confidence * 100))
                    + " · " + reasonLabel(context, row.reason);
            binding.footer.setText(footer);

            binding.getRoot().setOnClickListener(view -> {
                if (listener != null) {
                    listener.onClick(row);
                }
            });
            binding.getRoot().setOnLongClickListener(view -> {
                if (listener != null) {
                    listener.onLongClick(row);
                    return true;
                }
                return false;
            });
        }

        private String reasonLabel(Context context, String reason) {
            if ("ACCESSIBILITY_TEXT".equals(reason)) {
                return context.getString(R.string.recall_reason_accessibility);
            }
            if ("NOTIFICATION_REMOVED".equals(reason)) {
                return context.getString(R.string.recall_reason_removed);
            }
            return context.getString(R.string.recall_reason_updated);
        }
    }
}
