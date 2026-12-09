package com.filmkit.android44.adapter;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.filmkit.android44.R;
import com.filmkit.android44.model.Episode;

import java.util.ArrayList;
import java.util.List;

public class ServerTabAdapter extends RecyclerView.Adapter<ServerTabAdapter.ServerViewHolder> {

    public interface OnServerClickListener {
        void onServerClick(Episode server, int position);
    }

    private final Context context;
    private final List<Episode> servers;
    private final OnServerClickListener listener;
    private int selectedPosition = 0;

    public ServerTabAdapter(Context context, List<Episode> servers, OnServerClickListener listener) {
        this.context = context;
        this.servers = servers != null ? servers : new ArrayList<Episode>();
        this.listener = listener;
    }

    public void setServers(List<Episode> newServers) {
        servers.clear();
        if (newServers != null) {
            servers.addAll(newServers);
        }
        selectedPosition = 0;
        notifyDataSetChanged();
    }

    public void setSelectedPosition(int position) {
        if (position >= 0 && position < servers.size()) {
            int old = selectedPosition;
            selectedPosition = position;
            notifyItemChanged(old);
            notifyItemChanged(selectedPosition);
        }
    }

    public int getSelectedPosition() {
        return selectedPosition;
    }

    @NonNull
    @Override
    public ServerViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(context).inflate(R.layout.item_chip, parent, false);
        return new ServerViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull final ServerViewHolder holder, final int position) {
        final Episode server = servers.get(position);
        String name = server.getServerName();
        String formattedName = formatServerTitle(name);

        holder.tvChip.setText(formattedName);
        holder.tvChip.setSelected(position == selectedPosition);

        holder.itemView.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                int pos = holder.getAdapterPosition();
                if (pos == RecyclerView.NO_POSITION || pos >= servers.size()) return;
                int old = selectedPosition;
                selectedPosition = pos;
                notifyItemChanged(old);
                notifyItemChanged(selectedPosition);

                if (listener != null) {
                    listener.onServerClick(servers.get(pos), selectedPosition);
                }
            }
        });
    }

    private String formatServerTitle(String rawName) {
        if (rawName == null || rawName.trim().isEmpty()) return "🎬 Nguồn phát";
        String trimmed = rawName.trim();
        char first = trimmed.charAt(0);
        // Tránh nhân đôi emoji khi tên server đã bắt đầu bằng ký hiệu/emoji
        if (Character.isHighSurrogate(first) || (first >= 0x2600 && first <= 0x27BF)) {
            return trimmed;
        }
        String lower = trimmed.toLowerCase();
        if (lower.contains("thuyết minh") || lower.contains("thuyet minh")) {
            return "🎙️ " + trimmed;
        } else if (lower.contains("lồng tiếng") || lower.contains("long tieng")) {
            return "🔊 " + trimmed;
        } else if (lower.contains("vietsub")) {
            return "📝 " + trimmed;
        }
        return "🎬 " + trimmed;
    }

    @Override
    public int getItemCount() {
        return servers.size();
    }

    static class ServerViewHolder extends RecyclerView.ViewHolder {
        TextView tvChip;

        public ServerViewHolder(@NonNull View itemView) {
            super(itemView);
            tvChip = itemView.findViewById(R.id.tvChip);
        }
    }
}
