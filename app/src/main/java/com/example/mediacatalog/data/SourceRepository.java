package com.example.mediacatalog.data;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import androidx.annotation.NonNull;

import com.google.gson.Gson;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

public class SourceRepository {
    private static final String SOURCE_URL =
            "https://raw.githubusercontent.com/huy110-pr/phim-sources/main/sources.json";

    private static SourceRepository instance;

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();
    private final Gson gson = new Gson();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());

    private volatile List<SourceModel> sourceList = new ArrayList<>();
    private volatile boolean isLoaded = false;
    private volatile String lastError = null;

    private SourceRepository() {}

    public static synchronized SourceRepository getInstance() {
        if (instance == null) {
            instance = new SourceRepository();
        }
        return instance;
    }

    public interface OnSourcesLoadedListener {
        void onSuccess(List<SourceModel> sources);
        void onError(String error);
    }

    public void loadSources(Context context, OnSourcesLoadedListener listener) {
        loadSources(context, false, listener);
    }

    public void loadSources(Context context, boolean forceRefresh, OnSourcesLoadedListener listener) {
        if (!forceRefresh && isLoaded && !sourceList.isEmpty()) {
            listener.onSuccess(new ArrayList<>(sourceList));
            return;
        }

        Request request = buildRequest();
        client.newCall(request).enqueue(new okhttp3.Callback() {
            @Override
            public void onFailure(@NonNull okhttp3.Call call, @NonNull IOException e) {
                lastError = "Không thể tải danh sách nguồn: " + e.getMessage();
                postError(listener, lastError);
            }

            @Override
            public void onResponse(@NonNull okhttp3.Call call, @NonNull Response response) throws IOException {
                try (Response res = response) {
                    if (res.isSuccessful() && res.body() != null) {
                        List<SourceModel> parsed = parseSources(res.body().string());
                        if (parsed != null) {
                            sourceList = parsed;
                            isLoaded = true;
                            lastError = null;
                            List<SourceModel> copy = new ArrayList<>(parsed);
                            mainHandler.post(() -> listener.onSuccess(copy));
                        } else {
                            lastError = "Dữ liệu không hợp lệ";
                            postError(listener, lastError);
                        }
                    } else {
                        lastError = "Lỗi server: " + res.code();
                        postError(listener, lastError);
                    }
                } catch (Exception e) {
                    lastError = "Lỗi parse dữ liệu: " + e.getMessage();
                    postError(listener, lastError);
                }
            }
        });
    }

    /** Tải đồng bộ cho luồng nền (WorkManager). */
    public List<SourceModel> loadSourcesSync(boolean forceRefresh) throws IOException {
        if (!forceRefresh && isLoaded && !sourceList.isEmpty()) {
            return new ArrayList<>(sourceList);
        }
        Request request = buildRequest();
        try (Response response = client.newCall(request).execute()) {
            if (!response.isSuccessful() || response.body() == null) {
                throw new IOException("Lỗi server: " + response.code());
            }
            List<SourceModel> parsed = parseSources(response.body().string());
            if (parsed == null) {
                throw new IOException("Dữ liệu sources.json không hợp lệ");
            }
            sourceList = parsed;
            isLoaded = true;
            lastError = null;
            return new ArrayList<>(parsed);
        }
    }

    private Request buildRequest() {
        return new Request.Builder()
                .url(SOURCE_URL)
                .header("Cache-Control", "no-cache")
                .header("User-Agent",
                        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36")
                .build();
    }

    private List<SourceModel> parseSources(String json) {
        return parseSourcesJson(json, gson);
    }

    public static List<SourceModel> parseSourcesJson(String json) {
        return parseSourcesJson(json, new Gson());
    }

    private static List<SourceModel> parseSourcesJson(String json, Gson gsonInstance) {
        SourceResponse sourceResponse = gsonInstance.fromJson(json, SourceResponse.class);
        if (sourceResponse == null || sourceResponse.getSources() == null) {
            return null;
        }
        List<SourceModel> result = new ArrayList<>();
        for (SourceModel source : sourceResponse.getSources()) {
            if (source != null && source.getUrl() != null
                    && source.getUrl().toLowerCase(Locale.ROOT).startsWith("https://")) {
                result.add(source);
            }
        }
        return result;
    }

    private void postError(OnSourcesLoadedListener listener, String error) {
        mainHandler.post(() -> listener.onError(error));
    }

    public List<SourceModel> getSourceList() {
        return Collections.unmodifiableList(sourceList);
    }

    public boolean isLoaded() { return isLoaded; }
    public String getLastError() { return lastError; }
}
