package com.example.mediacatalog.ui;

import android.net.Uri;
import android.util.TypedValue;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageButton;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.core.content.ContextCompat;
import androidx.recyclerview.widget.DiffUtil;
import androidx.recyclerview.widget.RecyclerView;

import com.example.mediacatalog.R;
import com.example.mediacatalog.model.WebTab;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class TabAdapter extends RecyclerView.Adapter<TabAdapter.ViewHolder> {

    private List<WebTab> tabs;
    private String activeTabId;
    private OnTabActionListener listener;

    public interface OnTabActionListener {
        void onTabClick(WebTab tab);
        void onTabClose(WebTab tab);
    }

    public TabAdapter(List<WebTab> tabs, String activeTabId, OnTabActionListener listener) {
        this.tabs = tabs;
        this.activeTabId = activeTabId;
        this.listener = listener;
    }

    @NonNull
    @Override
    public ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext())
                .inflate(R.layout.item_tab, parent, false);
        return new ViewHolder(v);
    }

    @Override
    public void onBindViewHolder(@NonNull ViewHolder h, int position) {
        WebTab tab = tabs.get(position);

        h.tvTitle.setText(tab.getTitle());
        h.tvDomain.setText(extractDomain(tab.getUrl()));

        boolean isActive = tab.getId().equals(activeTabId);

        h.activeIndicator.setVisibility(isActive ? View.VISIBLE : View.GONE);

        // Đổi màu theo theme (light/dark)
        if (isActive) {
            // Tab đang active → màu primary
            h.tvTitle.setTextColor(
                    ContextCompat.getColor(h.itemView.getContext(), R.color.primary));
        } else {
            // Tab không active → màu text của theme hiện tại
            TypedValue tv = new TypedValue();
            h.itemView.getContext().getTheme().resolveAttribute(
                    android.R.attr.textColorPrimary, tv, true);
            if (tv.resourceId != 0) {
                h.tvTitle.setTextColor(
                        ContextCompat.getColor(h.itemView.getContext(), tv.resourceId));
            } else {
                h.tvTitle.setTextColor(tv.data);
            }
        }

        h.itemView.setOnClickListener(v -> {
            if (listener != null) listener.onTabClick(tab);
        });

        h.btnClose.setOnClickListener(v -> {
            if (listener != null) listener.onTabClose(tab);
        });
    }

    @Override
    public int getItemCount() {
        return tabs.size();
    }

    public void updateData(List<WebTab> newTabs, String activeId) {
        final List<WebTab> oldList = this.tabs;
        final String oldActiveId = this.activeTabId;
        final List<WebTab> updated = newTabs != null
                ? new ArrayList<>(newTabs)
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
                return Objects.equals(oldList.get(oldPos).getId(), updated.get(newPos).getId());
            }

            @Override
            public boolean areContentsTheSame(int oldPos, int newPos) {
                WebTab a = oldList.get(oldPos);
                WebTab b = updated.get(newPos);
                boolean oldActive = Objects.equals(a.getId(), oldActiveId);
                boolean newActive = Objects.equals(b.getId(), activeId);
                return oldActive == newActive
                        && Objects.equals(a.getTitle(), b.getTitle())
                        && Objects.equals(a.getUrl(), b.getUrl());
            }
        });
        this.tabs = updated;
        this.activeTabId = activeId;
        result.dispatchUpdatesTo(this);
    }

    private String extractDomain(String url) {
        try {
            String host = Uri.parse(url).getHost();
            return host != null ? host.replaceFirst("^www\\.", "") : url;
        } catch (Exception e) {
            return url;
        }
    }

    public static class ViewHolder extends RecyclerView.ViewHolder {
        TextView tvTitle, tvDomain;
        ImageButton btnClose;
        ImageView imgFavicon;
        View activeIndicator;

        public ViewHolder(@NonNull View itemView) {
            super(itemView);
            tvTitle = itemView.findViewById(R.id.tvTabTitle);
            tvDomain = itemView.findViewById(R.id.tvTabDomain);
            btnClose = itemView.findViewById(R.id.btnCloseTab);
            imgFavicon = itemView.findViewById(R.id.imgFavicon);
            activeIndicator = itemView.findViewById(R.id.activeIndicator);
        }
    }
}