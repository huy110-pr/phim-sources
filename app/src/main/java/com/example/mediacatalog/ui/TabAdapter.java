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
import androidx.recyclerview.widget.RecyclerView;

import com.example.mediacatalog.R;
import com.example.mediacatalog.model.WebTab;

import java.util.List;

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
        this.tabs = newTabs;
        this.activeTabId = activeId;
        notifyDataSetChanged();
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