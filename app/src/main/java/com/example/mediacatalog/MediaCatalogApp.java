package com.example.mediacatalog;

import android.app.Application;

import com.example.mediacatalog.util.AdFilterUtil;
import com.example.mediacatalog.util.SettingsManager;
import com.example.mediacatalog.worker.UpdateCheckWorker;

public class MediaCatalogApp extends Application {

    @Override
    public void onCreate() {
        super.onCreate();

        // Áp dụng dark mode đã lưu
        SettingsManager.applySavedMode(this);

        // Nạp danh sách domain chặn quảng cáo cá nhân
        AdFilterUtil.loadCustomHosts(this);

        // Lên lịch kiểm tra phim mới nếu người dùng đang bật
        if (UpdateCheckWorker.isPeriodicEnabled(this)) {
            UpdateCheckWorker.schedulePeriodic(this);
        } else {
            UpdateCheckWorker.cancelPeriodic(this);
        }
    }
}
