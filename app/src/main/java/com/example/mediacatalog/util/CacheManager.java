package com.example.mediacatalog.util;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Quản lý cache trạng thái kiểm tra phim mới và danh sách link đã thấy (chống báo trùng).
 */
public class CacheManager {

    private static final String PREFS = "app_cache";

    public static final String KEY_LAST_UPDATE_CHECK = "last_update_check";
    public static final String KEY_SEEN_LINKS = "seen_movie_links";
    public static final String KEY_SEEN_BASELINE_DONE = "seen_baseline_done";

    public static final long CACHE_DURATION_UPDATE = 6 * 60 * 60 * 1000L; // 6h
    private static final int MAX_SEEN_LINKS = 500;

    private final SharedPreferences prefs;

    public CacheManager(Context context) {
        prefs = context.getApplicationContext()
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    /** Đã đủ 6h kể từ lần check cuối chưa? */
    public boolean shouldCheckUpdate() {
        long last = prefs.getLong(KEY_LAST_UPDATE_CHECK, 0);
        return System.currentTimeMillis() - last > CACHE_DURATION_UPDATE;
    }

    public void markUpdateChecked() {
        prefs.edit().putLong(KEY_LAST_UPDATE_CHECK, System.currentTimeMillis()).apply();
    }

    public boolean hasSeenBaseline() {
        return prefs.getBoolean(KEY_SEEN_BASELINE_DONE, false);
    }

    public Set<String> getSeenLinks() {
        Set<String> result = new LinkedHashSet<>();
        String json = prefs.getString(KEY_SEEN_LINKS, null);
        if (json == null || json.isEmpty()) return result;
        try {
            JSONArray array = new JSONArray(json);
            for (int i = 0; i < array.length(); i++) {
                String link = array.optString(i, "");
                if (!link.isEmpty()) result.add(link);
            }
        } catch (JSONException ignored) {}
        return result;
    }

    public void addSeenLinks(Collection<String> newLinks, boolean markBaselineDone) {
        LinkedHashSet<String> all = new LinkedHashSet<>(getSeenLinks());
        for (String link : newLinks) {
            if (link == null || link.isEmpty()) continue;
            // Đưa link mới nhất xuống cuối để dễ cắt bỏ link cũ ở đầu
            all.remove(link);
            all.add(link);
        }
        while (all.size() > MAX_SEEN_LINKS) {
            String oldest = all.iterator().next();
            all.remove(oldest);
        }
        JSONArray array = new JSONArray();
        for (String link : all) {
            array.put(link);
        }
        SharedPreferences.Editor editor = prefs.edit()
                .putString(KEY_SEEN_LINKS, array.toString());
        if (markBaselineDone) {
            editor.putBoolean(KEY_SEEN_BASELINE_DONE, true);
        }
        editor.apply();
    }
}
