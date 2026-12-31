package com.example.mediacatalog;

import android.app.Application;

import com.example.mediacatalog.util.SettingsManager;
import com.example.mediacatalog.worker.UpdateCheckWorker;

public class MediaCatalogApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        // Áp dụng dark mode đã lưu
        SettingsManager.applySavedMode(this);

        // Lên lịch kiểm tra phim mới bằng WorkManager (an toàn khi khởi tạo từ nền)
        UpdateCheckWorker.schedulePeriodic(this);
    }
}
