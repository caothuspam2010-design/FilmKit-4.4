package com.filmkit.android44.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.filmkit.android44.R;
import com.filmkit.android44.model.WatchHistoryItem;

import java.util.ArrayList;
import java.util.List;

public class ContinueWatchingAdapter extends RecyclerView.Adapter<ContinueWatchingAdapter.ViewHolder> {

    public interface OnContinueWatchingListener {
        void onResumeWatch(WatchHistoryItem item);
        void onRemoveWatch(WatchHistoryItem item, int position);
    }

    private final Context context;
    private final List<WatchHistoryItem> historyList;
    private final OnContinueWatchingListener listener;

    public ContinueWatchingAdapter(Context context, OnContinueWatchingListener listener) {
        this.context = context;
        this.listener = listener;
        this.historyList = new ArrayList<>();
    }

    public void setHistoryList(List<WatchHistoryItem> items) {
        historyList.clear();
        if (items != null) {
            historyList.addAll(items);
        }
        notifyDataSetChanged();
    }

    public void removeItem(int position) {
        if (position >= 0 && position < historyList.size()) {
            historyList.remove(position);
            notifyItemRemoved(position);
        }
    }

    public int getHistoryCount() {
        return historyList.size();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_continue_watching, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
        final WatchHistoryItem item = historyList.get(position);

        holder.tvTitle.setText(item.getMovieName() != null ? item.getMovieName() : "");
        String epName = item.getEpisodeName() != null && !item.getEpisodeName().trim().isEmpty()
                ? item.getEpisodeName().trim() : "Xem dở";
        holder.tvEpisodeBadge.setText(epName);

        int percent = item.getProgressPercent();
        holder.progressBar.setProgress(percent > 0 ? percent : 5);
        holder.tvProgress.setText(item.getProgressFormatted() + " • " + epName);

        try {
            Glide.with(context.getApplicationContext())
                    .load(item.getPosterUrl())
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .placeholder(R.drawable.bg_card_corner)
                    .error(R.drawable.bg_card_corner)
                    .centerCrop()
                    .into(holder.ivPoster);
        } catch (Exception ignored) {}

        View.OnClickListener resumeClick = new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= historyList.size()) return;
                if (listener != null) {
                    listener.onResumeWatch(historyList.get(pos));
                }
            }
        };

        holder.itemView.setOnClickListener(resumeClick);
        holder.btnResume.setOnClickListener(resumeClick);
        holder.ivPlayOverlay.setOnClickListener(resumeClick);

        holder.btnRemove.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= historyList.size()) return;
                if (listener != null) {
                    listener.onRemoveWatch(historyList.get(pos), pos);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return historyList.size();
    }

    static class ViewHolder extends RecyclerView.ViewHolder {
        ImageView ivPoster;
        ImageView btnRemove;
        ImageView ivPlayOverlay;
        TextView tvEpisodeBadge;
        ProgressBar progressBar;
        TextView tvTitle;
        TextView tvProgress;
        Button btnResume;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPoster = itemView.findViewById(R.id.ivPoster);
            btnRemove = itemView.findViewById(R.id.btnRemove);
            ivPlayOverlay = itemView.findViewById(R.id.ivPlayOverlay);
            tvEpisodeBadge = itemView.findViewById(R.id.tvEpisodeBadge);
            progressBar = itemView.findViewById(R.id.progressBar);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvProgress = itemView.findViewById(R.id.tvProgress);
            btnResume = itemView.findViewById(R.id.btnResume);
        }
    }
}

