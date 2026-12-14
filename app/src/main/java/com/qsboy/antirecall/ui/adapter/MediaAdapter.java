/*
 * Copyright © 2016 - 2026 by GitHub.com/JasonQS
 * anti-recall.qsboy.com
 * All Rights Reserved
 */

package com.qsboy.antirecall.ui.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.ViewGroup;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.ListAdapter;
import androidx.recyclerview.widget.RecyclerView;

import com.qsboy.antirecall.R;
import com.qsboy.antirecall.data.model.MediaRow;
import com.qsboy.antirecall.databinding.ItemMediaBinding;
import com.qsboy.antirecall.ui.MediaThumbnailLoader;

import java.util.Objects;

public class MediaAdapter extends ListAdapter<MediaRow, MediaAdapter.Holder> {

    public interface Listener {
        void onClick(MediaRow row);
    }

    private static final DiffUtil.ItemCallback<MediaRow> DIFF =
            new DiffUtil.ItemCallback<MediaRow>() {
                @Override
                public boolean areItemsTheSame(@NonNull MediaRow oldItem, @NonNull MediaRow newItem) {
                    return oldItem.id == newItem.id;
                }

                @Override
                public boolean areContentsTheSame(@NonNull MediaRow oldItem, @NonNull MediaRow newItem) {
                    return oldItem.id == newItem.id
                            && Objects.equals(oldItem.localPath, newItem.localPath);
                }
            };

    private final Listener listener;

    public MediaAdapter(Listener listener) {
        super(DIFF);
        this.listener = listener;
    }

    @NonNull
    @Override
    public Holder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new Holder(ItemMediaBinding.inflate(
                LayoutInflater.from(parent.getContext()), parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull Holder holder, int position) {
        holder.bind(getItem(position));
    }

    final class Holder extends RecyclerView.ViewHolder {

        private final ItemMediaBinding binding;

        Holder(ItemMediaBinding binding) {
            super(binding.getRoot());
            this.binding = binding;
        }

        void bind(MediaRow row) {
            Context context = binding.getRoot().getContext();
            binding.kindLabel.setText(kindLabel(context, row.kind));
            MediaThumbnailLoader.get().load(binding.thumbnail, row.localPath, row.mime, row.kind);
            binding.getRoot().setOnClickListener(view -> {
                if (listener != null) {
                    listener.onClick(row);
                }
            });
        }

        private String kindLabel(Context context, String kind) {
            if ("IMAGE".equals(kind)) {
                return context.getString(R.string.media_kind_image);
            }
            if ("VIDEO".equals(kind)) {
                return context.getString(R.string.media_kind_video);
            }
            if ("VOICE".equals(kind)) {
                return context.getString(R.string.media_kind_voice);
            }
            return context.getString(R.string.media_kind_file);
        }
    }
}
