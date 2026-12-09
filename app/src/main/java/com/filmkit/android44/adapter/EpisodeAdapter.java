package com.filmkit.android44.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.filmkit.android44.R;
import com.filmkit.android44.model.EpisodeItem;

import java.util.ArrayList;
import java.util.List;

public class EpisodeAdapter extends RecyclerView.Adapter<EpisodeAdapter.EpisodeViewHolder> {

    public interface OnEpisodeClickListener {
        void onEpisodeClick(EpisodeItem episode, int index);
    }

    private final Context context;
    private final List<EpisodeItem> episodes;
    private final OnEpisodeClickListener listener;
    private int selectedPosition = 0;

    public EpisodeAdapter(Context context, OnEpisodeClickListener listener) {
        this.context = context;
        this.listener = listener;
        this.episodes = new ArrayList<>();
    }

    public void setEpisodes(List<EpisodeItem> newEpisodes) {
        episodes.clear();
        if (newEpisodes != null) {
            episodes.addAll(newEpisodes);
        }
        selectedPosition = 0;
        notifyDataSetChanged();
    }

    public void setSelectedEpisodeSlug(String slug) {
        if (slug == null) return;
        for (int i = 0; i < episodes.size(); i++) {
            if (slug.equalsIgnoreCase(episodes.get(i).getSlug())) {
                int old = selectedPosition;
                selectedPosition = i;
                notifyItemChanged(old);
                notifyItemChanged(selectedPosition);
                break;
            }
        }
    }

    public void setSelectedPosition(int position) {
        if (position >= 0 && position < episodes.size()) {
            int old = selectedPosition;
            selectedPosition = position;
            notifyItemChanged(old);
            notifyItemChanged(selectedPosition);
        }
    }

    public int getSelectedPosition() {
        return selectedPosition;
    }

    public EpisodeItem getSelectedEpisode() {
        if (selectedPosition >= 0 && selectedPosition < episodes.size()) {
            return episodes.get(selectedPosition);
        }
        return episodes.isEmpty() ? null : episodes.get(0);
    }

    @NonNull
    @Override
    public EpisodeViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_episode, parent, false);
        return new EpisodeViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final EpisodeViewHolder holder, final int position) {
        final EpisodeItem item = episodes.get(position);
        holder.tvEpisodeName.setText(item.getName());
        holder.tvEpisodeName.setSelected(position == selectedPosition);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= episodes.size()) return;
                int old = selectedPosition;
                selectedPosition = pos;
                notifyItemChanged(old);
                notifyItemChanged(selectedPosition);

                if (listener != null) {
                    listener.onEpisodeClick(episodes.get(pos), selectedPosition);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return episodes.size();
    }

    public static class EpisodeViewHolder extends RecyclerView.ViewHolder {
        TextView tvEpisodeName;

        public EpisodeViewHolder(@NonNull View itemView) {
            super(itemView);
            tvEpisodeName = itemView.findViewById(R.id.tvEpisodeName);
        }
    }
}
