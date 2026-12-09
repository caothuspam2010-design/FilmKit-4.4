package com.filmkit.android44.adapter;

import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.filmkit.android44.R;
import com.filmkit.android44.util.AppErrorLogger;

import java.util.ArrayList;
import java.util.List;

/**
 * RecyclerView adapter displaying recorded app error entries for Phone and Android TV Box.
 */
public class ErrorLogAdapter extends RecyclerView.Adapter<ErrorLogAdapter.ViewHolder> {

    public interface OnLogClickListener {
        void onLogClick(AppErrorLogger.ErrorEntry entry);
    }

    private final List<AppErrorLogger.ErrorEntry> entries = new ArrayList<>();
    private final OnLogClickListener listener;

    public ErrorLogAdapter(OnLogClickListener listener) {
        this.listener = listener;
    }

    public void setEntries(List<AppErrorLogger.ErrorEntry> newEntries) {
        entries.clear();
        if (newEntries != null) {
            entries.addAll(newEntries);
        }
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_error_log, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, int position) {
        final AppErrorLogger.ErrorEntry entry = entries.get(position);
        if (entry == null) {
            return;
        }

        holder.tvCategory.setText(entry.getCategoryDisplayName());
        holder.tvCategory.setBackground(createBadgeDrawable(getCategoryColor(entry.category)));
        holder.tvTime.setText(entry.getFormattedTime());
        String title = entry.title != null ? entry.title.trim() : "";
        String summary = entry.summary != null ? entry.summary.trim() : "";
        holder.tvTitle.setText(title.isEmpty() ? "(Không có tiêu đề)" : title);
        holder.tvSummary.setText(summary.isEmpty() ? "(Không có tóm tắt)" : summary);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= entries.size()) {
                    return;
                }
                if (listener != null) {
                    listener.onLogClick(entries.get(pos));
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return entries.size();
    }

    private static int getCategoryColor(String category) {
        if (AppErrorLogger.CATEGORY_CRASH.equals(category)) {
            return Color.parseColor("#E50914");
        }
        if (AppErrorLogger.CATEGORY_SOURCE.equals(category)) {
            return Color.parseColor("#2979FF");
        }
        return Color.parseColor("#EF6C00");
    }

    private static GradientDrawable createBadgeDrawable(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setShape(GradientDrawable.RECTANGLE);
        drawable.setCornerRadius(12f);
        drawable.setColor(color);
        return drawable;
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        final TextView tvCategory;
        final TextView tvTime;
        final TextView tvTitle;
        final TextView tvSummary;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvCategory = itemView.findViewById(R.id.tvLogCategory);
            tvTime = itemView.findViewById(R.id.tvLogTime);
            tvTitle = itemView.findViewById(R.id.tvLogTitle);
            tvSummary = itemView.findViewById(R.id.tvLogSummary);
        }
    }
}
