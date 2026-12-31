package com.example.mediacatalog.model;

import android.os.Bundle;

/**
 * Lưu thông tin metadata của một tab (KHÔNG giữ tham chiếu WebView để tránh rò rỉ Activity).
 */
public class WebTab {
    private String id;
    private String openedUrl;
    private String url;
    private String title;
    private long lastAccessTime;
    private Bundle savedState;

    public WebTab(String id, String url) {
        this.id = id;
        this.openedUrl = url != null ? url : "";
        this.url = this.openedUrl;
        this.title = this.openedUrl;
        this.lastAccessTime = System.currentTimeMillis();
    }

    public String getId() { return id; }
    public void setId(String id) { this.id = id; }

    public String getOpenedUrl() { return openedUrl != null ? openedUrl : ""; }
    public void setOpenedUrl(String openedUrl) { this.openedUrl = openedUrl != null ? openedUrl : ""; }

    public String getUrl() { return url != null ? url : ""; }
    public void setUrl(String url) { this.url = url != null ? url : ""; }

    public String getTitle() { return title != null && !title.isEmpty() ? title : getUrl(); }
    public void setTitle(String title) { this.title = title; }

    public long getLastAccessTime() { return lastAccessTime; }
    public void setLastAccessTime(long time) { this.lastAccessTime = time; }

    public Bundle getSavedState() { return savedState; }
    public void setSavedState(Bundle savedState) { this.savedState = savedState; }
}
