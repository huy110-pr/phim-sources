package com.example.mediacatalog.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;

import com.example.mediacatalog.R;
import com.example.mediacatalog.data.SourceModel;

import java.util.List;

public class SourceAdapter extends RecyclerView.Adapter<SourceAdapter.ViewHolder> {

    private List<SourceModel> sources;
    private OnSourceClickListener listener;

    public interface OnSourceClickListener {
        void onSourceClick(SourceModel source);
    }

    public SourceAdapter(List<SourceModel> sources, OnSourceClickListener listener) {
        this.sources = sources;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View view = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_source, parent, false);
        return new ViewHolder(view);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder holder, int position) {
        SourceModel source = sources.get(position);
        holder.tvName.setText(source.getName());
        holder.tvDescription.setText(source.getDescription());
        holder.tvUrl.setText(source.getUrl());
        holder.tvIcon.setText(source.getIcon() != null ? source.getIcon() : "🎬");

        holder.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onSourceClick(source);
        });
    }

    @Override
    public int getItemCount() {
        return sources.size();
    }

    public void updateData(List<SourceModel> newSources) {
        this.sources = newSources;
        notifyDataSetChanged();
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvName, tvDescription, tvUrl, tvIcon;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvName = itemView.findViewById(R.id.tvName);
            tvDescription = itemView.findViewById(R.id.tvDescription);
            tvUrl = itemView.findViewById(R.id.tvUrl);
            tvIcon = itemView.findViewById(R.id.tvIcon);
        }
    }
}