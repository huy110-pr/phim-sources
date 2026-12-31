package com.example.mediacatalog.ui;

import android.os.Bundle;

import com.example.mediacatalog.model.WebTab;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Quản lý metadata của các tab đang mở.
 * WebView thực tế do WebViewActivity sở hữu và hủy trong onDestroy() để tránh rò rỉ Activity.
 */
public class TabManager {

    private static TabManager instance;
    private final List<WebTab> tabs = new ArrayList<>();
    private String activeTabId = null;

    private TabManager() {}

    public static synchronized TabManager getInstance() {
        if (instance == null) instance = new TabManager();
        return instance;
    }

    public WebTab createNewTab(String url) {
        String id = UUID.randomUUID().toString();
        WebTab tab = new WebTab(id, url);
        tabs.add(tab);
        activeTabId = id;
        return tab;
    }

    public WebTab findByOpenedUrl(String url) {
        if (url == null || url.isEmpty()) return null;
        for (int i = tabs.size() - 1; i >= 0; i--) {
            WebTab t = tabs.get(i);
            if (url.equals(t.getOpenedUrl()) || url.equals(t.getUrl())) {
                return t;
            }
        }
        return null;
    }

    public WebTab getTabById(String id) {
        if (id == null) return null;
        for (WebTab t : tabs) {
            if (t.getId().equals(id)) return t;
        }
        return null;
    }

    /** Trả về bản copy để code bên ngoài không sửa trực tiếp list gốc. */
    public List<WebTab> getAllTabs() {
        return new ArrayList<>(tabs);
    }

    public Set<String> getAllTabIds() {
        Set<String> ids = new HashSet<>();
        for (WebTab t : tabs) {
            ids.add(t.getId());
        }
        return ids;
    }

    public WebTab getActiveTab() {
        return getTabById(activeTabId);
    }

    public void setActiveTab(String id) {
        activeTabId = id;
        WebTab tab = getTabById(id);
        if (tab != null) {
            tab.setLastAccessTime(System.currentTimeMillis());
        }
    }

    public String getActiveTabId() {
        return activeTabId;
    }

    public void closeTab(String id) {
        WebTab toRemove = getTabById(id);
        if (toRemove == null) return;

        toRemove.setSavedState(null);
        tabs.remove(toRemove);

        if (id.equals(activeTabId)) {
            if (!tabs.isEmpty()) {
                activeTabId = tabs.get(tabs.size() - 1).getId();
            } else {
                activeTabId = null;
            }
        }
    }

    public void closeAllTabs() {
        for (WebTab t : tabs) {
            t.setSavedState(null);
        }
        tabs.clear();
        activeTabId = null;
    }

    public int getTabCount() {
        return tabs.size();
    }

    public void updateTabInfo(String tabId, String url, String title) {
        WebTab t = getTabById(tabId);
        if (t == null) return;
        if (url != null && !url.isEmpty()) t.setUrl(url);
        if (title != null && !title.isEmpty()) t.setTitle(title);
    }

    public void saveTabState(String tabId, Bundle state) {
        WebTab t = getTabById(tabId);
        if (t != null) {
            t.setSavedState(state);
        }
    }
}
