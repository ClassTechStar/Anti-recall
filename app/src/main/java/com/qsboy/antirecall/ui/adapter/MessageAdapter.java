/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui.adapter;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.model.MessageRow;
import com.qsboy.antirecall.databinding.ItemMessageBinding;
import com.qsboy.antirecall.ui.MessageText;
import com.qsboy.antirecall.ui.TimeFormat;

import java.util.Objects;

public class MessageAdapter extends ListAdapter<MessageRow, MessageAdapter.Holder> {

    public interface OnMessageLongClickListener {
        void onLongClick(MessageRow row);
    }

    private static final DiffUtil.ItemCallback<MessageRow> DIFF =
            new DiffUtil.ItemCallback<MessageRow>() {
                @Override
                public boolean areItemsTheSame(@NonNull MessageRow oldItem, @NonNull MessageRow newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull MessageRow oldItem, @NonNull MessageRow newItem) {
                    return oldItem.id == newItem.id
                            && Objects.equals(oldItem.text, newItem.text)
                            && Objects.equals(oldItem.recallId, newItem.recallId)
                            && Objects.equals(oldItem.recallStatus, newItem.recallStatus)
                            && Objects.equals(oldItem.mediaPath, newItem.mediaPath);
                }
            };

    private final OnMessageLongClickListener longClickListener;

    public MessageAdapter(OnMessageLongClickListener longClickListener) {
        super(DIFF);
        this.longClickListener = longClickListener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        ItemMessageBinding binding = ItemMessageBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false);
        return new Holder(binding);
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position));
    }

    final class Holder extends RecyclerView.ViewHolder {

        private final ItemMessageBinding binding;

        Holder(ItemMessageBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(MessageRow row) {
            android.content.Context context = binding.getRoot().getContext();
            String sender = row.senderName == null || row.senderName.trim().isEmpty()
                    ? context.getString(R.string.message_sender_unknown) : row.senderName;
            binding.sender.setText(sender);
            binding.time.setText(TimeFormat.format(context, row.timestamp));

            String body = MessageText.display(context, row.kind, row.text);
            if (row.mediaPath != null && !row.mediaPath.isEmpty()) {
                body = body + "\n" + context.getString(R.string.message_media_saved);
            }
            binding.body.setText(body);

            if (row.recallId != null) {
                boolean falsePositive = "FALSE_POSITIVE".equals(row.recallStatus);
                boolean suspected = !"RECALLED".equals(row.recallStatus) && !falsePositive;
                float confidence = row.recallConfidence == null ? 0f : row.recallConfidence;
                String status = (falsePositive
                        ? context.getString(R.string.recall_status_false_positive)
                        : suspected
                        ? context.getString(R.string.recall_status_suspected)
                        : context.getString(R.string.recall_status_recalled))
                        + " · " + context.getString(R.string.recall_confidence,
                        Math.round(confidence * 100));
                binding.recallChip.setVisibility(View.VISIBLE);
                binding.recallChip.setText(status);
                binding.recallChip.setBackgroundResource(suspected || falsePositive
                        ? R.drawable.bg_chip_suspected : R.drawable.bg_chip_recall);
                binding.recallChip.setTextColor(ContextCompat.getColor(context,
                        suspected || falsePositive ? R.color.warning_amber : R.color.recall_red));
            } else {
                binding.recallChip.setVisibility(View.GONE);
            }

            binding.getRoot().setOnLongClickListener(view -> {
                if (longClickListener != null) {
                    longClickListener.onLongClick(row);
                    return true;
                }
                return false;
            });
        }
    }
}
