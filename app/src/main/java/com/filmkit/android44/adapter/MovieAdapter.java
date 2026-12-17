package com.filmkit.android44.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.bumptech.glide.Glide;
import com.bumptech.glide.load.engine.DiskCacheStrategy;
import com.filmkit.android44.R;
import com.filmkit.android44.model.MovieItem;

import java.util.ArrayList;
import java.util.List;

public class MovieAdapter extends RecyclerView.Adapter<MovieAdapter.MovieViewHolder> {

    public interface OnMovieClickListener {
        void onMovieClick(MovieItem movie);
    }

    private final Context context;
    private final List<MovieItem> movies;
    private final boolean isGrid;
    private final OnMovieClickListener listener;

    public MovieAdapter(Context context, boolean isGrid, OnMovieClickListener listener) {
        this.context = context;
        this.isGrid = isGrid;
        this.listener = listener;
        this.movies = new ArrayList<>();
    }

    public void setMovies(List<MovieItem> newMovies) {
        movies.clear();
        if (newMovies != null) {
            movies.addAll(newMovies);
        }
        notifyDataSetChanged();
    }

    public void addMovies(List<MovieItem> newMovies) {
        if (newMovies != null && !newMovies.isEmpty()) {
            int startPos = movies.size();
            movies.addAll(newMovies);
            notifyItemRangeInserted(startPos, newMovies.size());
        }
    }

    @NonNull
    @Override
    public MovieViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        int layoutId = isGrid ? R.layout.item_movie_card : R.layout.item_movie_horizontal;
        View view = LayoutInflater.from(context).inflate(layoutId, parent, false);
        return new MovieViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull MovieViewHolder holder, int position) {
        final MovieItem movie = movies.get(position);
        if (movie == null) return;

        holder.tvTitle.setText(movie.getName());

        if (movie.getYear() > 0) {
            holder.tvYear.setText(String.valueOf(movie.getYear()));
            holder.tvYear.setVisibility(View.VISIBLE);
        } else if (!movie.getOriginName().isEmpty()) {
            holder.tvYear.setText(movie.getOriginName());
            holder.tvYear.setVisibility(View.VISIBLE);
        } else {
            holder.tvYear.setVisibility(View.GONE);
        }

        String quality = (movie.getQuality() != null && !movie.getQuality().isEmpty()) ? movie.getQuality() : "HD";
        String lang = movie.getLang() != null ? movie.getLang() : "";
        String badge = quality;
        if (!lang.isEmpty()) {
            String lower = lang.toLowerCase();
            boolean hasTM = lower.contains("thuyết minh") || lower.contains("thuyet minh");
            boolean hasLT = lower.contains("lồng tiếng") || lower.contains("long tieng");
            if (hasTM && hasLT) {
                badge += " • TM+LT";
            } else if (hasTM) {
                badge += " • TM";
            } else if (hasLT) {
                badge += " • LT";
            }
        }
        holder.tvQuality.setText(badge);
        holder.tvQuality.setVisibility(View.VISIBLE);

        if (movie.getEpisodeCurrent() != null && !movie.getEpisodeCurrent().isEmpty()) {
            holder.tvEpisode.setText(movie.getEpisodeCurrent());
            holder.tvEpisode.setVisibility(View.VISIBLE);
        } else {
            holder.tvEpisode.setVisibility(View.GONE);
        }

        // Load image using Glide safely with ApplicationContext
        try {
            Glide.with(context.getApplicationContext())
                    .load(movie.getPosterUrl())
                    .diskCacheStrategy(DiskCacheStrategy.ALL)
                    .placeholder(R.drawable.bg_card_corner)
                    .error(R.drawable.bg_card_corner)
                    .centerCrop()
                    .into(holder.ivPoster);
        } catch (Exception ignored) {}

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                if (listener != null) {
                    listener.onMovieClick(movie);
                }
            }
        });

        // Subtle Leanback-style D-Pad focus zoom for Android TV Box navigation
        holder.itemView.setOnFocusChangeListener(new View.OnFocusChangeListener() {
            @Override
            public void onFocusChange(View v, boolean hasFocus) {
                float scale = hasFocus ? 1.05f : 1.0f;
                v.animate().scaleX(scale).scaleY(scale).setDuration(120).start();
            }
        });
    }

    @Override
    public int getItemCount() {
        return movies.size();
    }

    public static class MovieViewHolder extends RecyclerView.ViewHolder {
        ImageView ivPoster;
        TextView tvQuality;
        TextView tvEpisode;
        TextView tvTitle;
        TextView tvYear;

        public MovieViewHolder(@NonNull View itemView) {
            super(itemView);
            ivPoster = itemView.findViewById(R.id.ivPoster);
            tvQuality = itemView.findViewById(R.id.tvQuality);
            tvEpisode = itemView.findViewById(R.id.tvEpisode);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvYear = itemView.findViewById(R.id.tvYear);
        }
    }
}
