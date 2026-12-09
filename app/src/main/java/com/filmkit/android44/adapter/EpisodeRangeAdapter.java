package com.filmkit.android44.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.filmkit.android44.R;
import com.filmkit.android44.model.EpisodeRange;

import java.util.ArrayList;
import java.util.List;

public class EpisodeRangeAdapter extends RecyclerView.Adapter<EpisodeRangeAdapter.ViewHolder> {

    public interface OnRangeClickListener {
        void onRangeClick(EpisodeRange range, int position);
    }

    private final Context context;
    private final List<EpisodeRange> ranges;
    private final OnRangeClickListener listener;
    private int selectedPosition = 0;

    public EpisodeRangeAdapter(Context context, List<EpisodeRange> ranges, OnRangeClickListener listener) {
        this.context = context;
        this.ranges = ranges != null ? ranges : new ArrayList<EpisodeRange>();
        this.listener = listener;
    }

    public void setRanges(List<EpisodeRange> newRanges) {
        ranges.clear();
        if (newRanges != null) {
            ranges.addAll(newRanges);
        }
        selectedPosition = 0;
        notifyDataSetChanged();
    }

    public void setSelectedPosition(int position) {
        if (position >= 0 && position < ranges.size()) {
            int old = selectedPosition;
            selectedPosition = position;
            notifyItemChanged(old);
            notifyItemChanged(selectedPosition);
        }
    }

    public int getSelectedPosition() {
        return selectedPosition;
    }

    public EpisodeRange getSelectedRange() {
        if (selectedPosition >= 0 && selectedPosition < ranges.size()) {
            return ranges.get(selectedPosition);
        }
        return ranges.isEmpty() ? null : ranges.get(0);
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_chip, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ViewHolder holder, final int position) {
        final EpisodeRange range = ranges.get(position);
        holder.tvChip.setText(range.getLabel());
        holder.tvChip.setSelected(position == selectedPosition);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= ranges.size()) return;
                int old = selectedPosition;
                selectedPosition = pos;
                notifyItemChanged(old);
                notifyItemChanged(selectedPosition);

                if (listener != null) {
                    listener.onRangeClick(ranges.get(pos), selectedPosition);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return ranges.size();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvChip;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvChip = itemView.findViewById(R.id.tvChip);
        }
    }
}

