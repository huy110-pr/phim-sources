package com.example.mediacatalog.worker;

import android.Manifest;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.core.app.NotificationCompat;
import androidx.core.content.ContextCompat;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import com.example.mediacatalog.data.DatabaseHelper;
import com.example.mediacatalog.data.SourceModel;
import com.example.mediacatalog.data.SourceRepository;
import com.example.mediacatalog.ui.MainActivity;
import com.example.mediacatalog.util.AdFilterUtil;
import com.example.mediacatalog.util.CacheManager;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.select.Elements;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/**
 * Worker kiểm tra phim mới bằng WorkManager.
 * - An toàn khi app khởi động từ nền (không dùng startForegroundService).
 * - Lấy danh sách nguồn HTTPS từ sources.json.
 * - Lưu các link đã thấy để tránh thông báo trùng lặp.
 */
public class UpdateCheckWorker extends Worker {

    private static final String TAG = "UpdateCheckWorker";
    private static final String CHANNEL_ID = "UpdateChannel";
    private static final int NOTIFICATION_ID = 2;
    private static final String PERIODIC_WORK_NAME = "media_catalog_periodic_update";
    private static final String ONETIME_WORK_NAME = "media_catalog_manual_update";
    private static final int MAX_NEW_PER_RUN = 10;
    public static final String PREFS_SETTINGS = "app_settings";
    public static final String KEY_AUTO_UPDATE_ENABLED = "auto_update_enabled";

    private final OkHttpClient client = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build();

    public UpdateCheckWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    public static void schedulePeriodic(@NonNull Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(
                UpdateCheckWorker.class, 6, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build();

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request);
    }

    public static void cancelPeriodic(@NonNull Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME);
    }

    public static boolean isPeriodicEnabled(@NonNull Context context) {
        return context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .getBoolean(KEY_AUTO_UPDATE_ENABLED, true);
    }

    public static void setPeriodicEnabled(@NonNull Context context, boolean enabled) {
        context.getSharedPreferences(PREFS_SETTINGS, Context.MODE_PRIVATE)
                .edit()
                .putBoolean(KEY_AUTO_UPDATE_ENABLED, enabled)
                .apply();
        if (enabled) {
            schedulePeriodic(context);
        } else {
            cancelPeriodic(context);
        }
    }

    public static void enqueueOneTime(@NonNull Context context) {
        Constraints constraints = new Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build();

        OneTimeWorkRequest request = new OneTimeWorkRequest.Builder(UpdateCheckWorker.class)
                .setConstraints(constraints)
                .build();

        WorkManager.getInstance(context).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        CacheManager cacheManager = new CacheManager(context);

        List<SourceModel> sources;
        try {
            sources = SourceRepository.getInstance().loadSourcesSync(true);
        } catch (IOException e) {
            Log.w(TAG, "Không tải được sources.json: " + e.getMessage());
            return Result.retry();
        } catch (Exception e) {
            Log.e(TAG, "Lỗi parse sources.json: " + e.getMessage());
            return Result.failure();
        }

        if (sources.isEmpty()) {
            cacheManager.markUpdateChecked();
            return Result.success();
        }

        Set<String> bookmarkedLinks = new HashSet<>();
        try (DatabaseHelper dbHelper = new DatabaseHelper(context)) {
            for (DatabaseHelper.BookmarkItem item : dbHelper.getAllBookmarks()) {
                if (item.link != null) bookmarkedLinks.add(item.link);
            }
        }

        Set<String> seenLinks = cacheManager.getSeenLinks();
        boolean isFirstBaseline = !cacheManager.hasSeenBaseline();
        Set<String> discoveredLinks = new LinkedHashSet<>();
        List<String> newMovies = new ArrayList<>();
        int succeeded = 0;

        for (SourceModel source : sources) {
            String url = source.getUrl();
            if (url == null || !url.toLowerCase(Locale.ROOT).startsWith("https://")) continue;

            try {
                Request request = new Request.Builder()
                        .url(url)
                        .header("User-Agent",
                                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) " +
                                        "AppleWebKit/537.36 (KHTML, like Gecko) " +
                                        "Chrome/120.0.0.0 Safari/537.36")
                        .build();

                try (Response response = client.newCall(request).execute()) {
                    if (!response.isSuccessful() || response.body() == null) continue;
                    String html = response.body().string();
                    succeeded++;

                    Document doc = Jsoup.parse(html, url);
                    Elements items = doc.select("a");
                    int perSourceCount = 0;

                    for (Element item : items) {
                        String title = item.text().trim();
                        String link = item.attr("abs:href").trim();

                        if (title.length() <= 5 || link.isEmpty()) continue;
                        if (!link.toLowerCase(Locale.ROOT).startsWith("https://")) continue;
                        if (AdFilterUtil.isAd(title, link)) continue;

                        discoveredLinks.add(link);

                        if (!isFirstBaseline
                                && !seenLinks.contains(link)
                                && !bookmarkedLinks.contains(link)
                                && newMovies.size() < MAX_NEW_PER_RUN) {
                            newMovies.add(title);
                        }

                        perSourceCount++;
                        if (perSourceCount >= 30) break;
                    }
                }
            } catch (Exception e) {
                Log.w(TAG, "Lỗi fetch " + url + ": " + e.getMessage());
            }
        }

        if (succeeded == 0) {
            return Result.retry();
        }

        cacheManager.addSeenLinks(discoveredLinks, true);
        cacheManager.markUpdateChecked();

        if (!isFirstBaseline && !newMovies.isEmpty()) {
            sendNotification(context, "Có " + newMovies.size() + " phim mới!", newMovies);
        }

        return Result.success();
    }

    private void sendNotification(Context context, String title, List<String> movieTitles) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                && ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED) {
            return;
        }

        createNotificationChannel(context);
        NotificationManager manager =
                (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) return;

        Intent intent = new Intent(context, MainActivity.class);
        PendingIntent pendingIntent = PendingIntent.getActivity(
                context, 0, intent,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE
        );

        StringBuilder notificationText = new StringBuilder();
        int previewCount = Math.min(3, movieTitles.size());
        for (int i = 0; i < previewCount; i++) {
            notificationText.append("• ").append(movieTitles.get(i));
            if (i < previewCount - 1) notificationText.append("\n");
        }
        if (movieTitles.size() > 3) {
            notificationText.append("\n... và ").append(movieTitles.size() - 3).append(" phim khác");
        }

        Notification notification = new NotificationCompat.Builder(context, CHANNEL_ID)
                .setContentTitle(title)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(notificationText))
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                .build();

        manager.notify(NOTIFICATION_ID, notification);
    }

    private void createNotificationChannel(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationChannel channel = new NotificationChannel(
                    CHANNEL_ID,
                    "Cập nhật phim",
                    NotificationManager.IMPORTANCE_DEFAULT
            );
            NotificationManager manager = context.getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(channel);
            }
        }
    }
}
