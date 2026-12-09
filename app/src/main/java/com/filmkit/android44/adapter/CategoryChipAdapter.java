package com.filmkit.android44.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.filmkit.android44.R;

import java.util.ArrayList;
import java.util.List;

public class CategoryChipAdapter extends RecyclerView.Adapter<CategoryChipAdapter.ChipViewHolder> {

    public interface OnChipClickListener {
        void onChipClick(String chipName, int position);
    }

    private final Context context;
    private final List<String> chips;
    private final OnChipClickListener listener;
    private int selectedPosition = 0;

    public CategoryChipAdapter(Context context, List<String> chips, OnChipClickListener listener) {
        this.context = context;
        this.chips = chips != null ? chips : new ArrayList<String>();
        this.listener = listener;
    }

    public void setSelectedPosition(int position) {
        if (position >= 0 && position < chips.size()) {
            int old = selectedPosition;
            selectedPosition = position;
            notifyItemChanged(old);
            notifyItemChanged(selectedPosition);
        }
    }

    @NonNull
    @Override
    public ChipViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_chip, parent, false);
        return new ChipViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ChipViewHolder holder, final int position) {
        final String chip = chips.get(position);
        holder.tvChip.setText(chip);
        holder.tvChip.setSelected(position == selectedPosition);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= chips.size()) return;
                int old = selectedPosition;
                selectedPosition = pos;
                notifyItemChanged(old);
                notifyItemChanged(selectedPosition);

                if (listener != null) {
                    listener.onChipClick(chips.get(pos), selectedPosition);
                }
            }
        });
    }

    @Override
    public int getItemCount() {
        return chips.size();
    }

    public static class ChipViewHolder extends RecyclerView.ViewHolder {
        TextView tvChip;

        public ChipViewHolder(@NonNull View itemView) {
            super(itemView);
            tvChip = itemView.findViewById(R.id.tvChip);
        }
    }
}
