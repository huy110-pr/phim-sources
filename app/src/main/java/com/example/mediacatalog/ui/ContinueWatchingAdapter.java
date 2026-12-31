package com.example.mediacatalog.ui;

import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.mediacatalog.R;
import com.example.mediacatalog.data.ContinueWatchingHelper;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.TimeUnit;

public class ContinueWatchingAdapter
        extends RecyclerView.Adapter<ContinueWatchingAdapter.VH> {

    public interface Listener {
        void onClick(ContinueWatchingHelper.Item item);
        void onRemove(ContinueWatchingHelper.Item item);
    }

    private List<ContinueWatchingHelper.Item> items = new ArrayList<>();
    private final Listener listener;

    public ContinueWatchingAdapter(Listener listener) {
        this.listener = listener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_continue_watching, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        ContinueWatchingHelper.Item item = items.get(position);

        h.tvTitle.setText(item.title);

        // Episode
        if (item.episode != null && !item.episode.isEmpty()) {
            h.tvEpisode.setVisibility(View.VISIBLE);
            h.tvEpisode.setText(item.episode);
        } else {
            h.tvEpisode.setVisibility(View.GONE);
        }

        // Time
        h.tvTime.setText(formatTimeAgo(item.lastWatched));

        // Click item
        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onClick(item);
        });

        // Click X
        h.btnRemove.setOnClickListener(v -> {
            if (listener != null) listener.onRemove(item);
        });
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    public void updateData(List<ContinueWatchingHelper.Item> newItems) {
        final List<ContinueWatchingHelper.Item> oldList = this.items;
        final List<ContinueWatchingHelper.Item> updated = newItems != null
                ? new ArrayList<>(newItems)
                : new ArrayList<>();
        DiffUtil.DiffResult result = DiffUtil.calculateDiff(new DiffUtil.Callback() {
            @Override
            public int getOldListSize() {
                return oldList.size();
            }

            @Override
            public int getNewListSize() {
                return updated.size();
            }

            @Override
            public boolean areItemsTheSame(int oldPos, int newPos) {
                return oldList.get(oldPos).id == updated.get(newPos).id;
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                ContinueWatchingHelper.Item a = oldList.get(oldPos);
                ContinueWatchingHelper.Item b = updated.get(newPos);
                return Objects.equals(a.title, b.title)
                        && Objects.equals(a.link, b.link)
                        && Objects.equals(a.episode, b.episode)
                        && a.lastWatched == b.lastWatched;
            }
        });
        this.items = updated;
        result.dispatchUpdatesTo(this);
    }

    /** Format: "2 phút trước", "1 giờ trước", "3 ngày trước" */
    private String formatTimeAgo(long timestamp) {
        long diff = System.currentTimeMillis() - timestamp;

        long minutes = TimeUnit.MILLISECONDS.toMinutes(diff);
        if (minutes < 1) return "Vừa xong";
        if (minutes < 60) return minutes + " phút trước";

        long hours = TimeUnit.MILLISECONDS.toHours(diff);
        if (hours < 24) return hours + " giờ trước";

        long days = TimeUnit.MILLISECONDS.toDays(diff);
        if (days < 30) return days + " ngày trước";

        return "Lâu rồi";
    }

    public static class VH extends RecyclerView.ViewHolder {
        TextView tvTitle, tvEpisode, tvTime;
        ImageButton btnRemove;

        public VH(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvTitle);
            tvEpisode = itemView.findViewById(R.id.tvEpisode);
            tvTime = itemView.findViewById(R.id.tvTime);
            btnRemove = itemView.findViewById(R.id.btnRemove);
        }
    }
}