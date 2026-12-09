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

public class HistoryAdapter extends RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder> {

    public interface OnHistoryActionListener {
        void onResume(WatchHistoryItem item);
        void onDelete(WatchHistoryItem item, int position);
    }

    private final Context context;
    private final List<WatchHistoryItem> historyList;
    private final OnHistoryActionListener listener;

    public HistoryAdapter(Context context, OnHistoryActionListener listener) {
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

    @NonNull
    @Override
    public HistoryViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_history, parent, false);
        return new HistoryViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final HistoryViewHolder holder, int position) {
        final WatchHistoryItem item = historyList.get(position);

        holder.tvMovieTitle.setText(item.getMovieName());
        holder.tvEpisodeName.setText(item.getEpisodeName() != null && !item.getEpisodeName().isEmpty()
                ? "Đang xem: " + item.getEpisodeName() : "Đang xem dở");

        holder.progressBar.setProgress(item.getProgressPercent());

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
                    listener.onResume(historyList.get(pos));
                }
            }
        };
        holder.btnResume.setOnClickListener(resumeClick);
        holder.itemView.setOnClickListener(resumeClick);

        holder.btnDelete.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= historyList.size()) return;
                if (listener != null) {
                    listener.onDelete(historyList.get(pos), pos);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return historyList.size();
    }

    public static class HistoryViewHolder extends RecyclerView.ViewHolder {
        ImageView ivPoster;
        TextView tvMovieTitle;
        TextView tvEpisodeName;
        ProgressBar progressBar;
        Button btnResume;
        Button btnDelete;

        public HistoryViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPoster = itemView.findViewById(R.id.ivPoster);
            tvMovieTitle = itemView.findViewById(R.id.tvMovieTitle);
            tvEpisodeName = itemView.findViewById(R.id.tvEpisodeName);
            progressBar = itemView.findViewById(R.id.progressBar);
            btnResume = itemView.findViewById(R.id.btnResume);
            btnDelete = itemView.findViewById(R.id.btnDelete);
        }
    }
}
