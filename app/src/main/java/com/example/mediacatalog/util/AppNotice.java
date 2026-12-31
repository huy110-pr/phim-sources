package com.example.mediacatalog.util;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.AccelerateInterpolator;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.ColorRes;
import androidx.annotation.DrawableRes;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.example.mediacatalog.R;

/**
 * Thông báo thao tác nổi kiểu pill hiện đại (hoạt động đồng nhất từ Android 7 đến Android 16).
 * - Có 4 trạng thái màu: SUCCESS, INFO, WARNING, ERROR
 * - Thay thế ngay thông báo trước (không xếp hàng chờ lâu như Toast mặc định)
 * - Tự tránh thanh cử chỉ / thanh điều hướng và hỗ trợ chạm để đóng hoặc nút hành động nhanh
 */
public final class AppNotice {

    public enum Type {
        SUCCESS(R.color.notice_success, R.drawable.ic_notice_success),
        INFO(R.color.notice_info, R.drawable.ic_notice_info),
        WARNING(R.color.notice_warning, R.drawable.ic_notice_warning),
        ERROR(R.color.notice_error, R.drawable.ic_notice_error);

        @ColorRes final int colorRes;
        @DrawableRes final int iconRes;

        Type(@ColorRes int colorRes, @DrawableRes int iconRes) {
            this.colorRes = colorRes;
            this.iconRes = iconRes;
        }
    }

    private static final int TAG_NOTICE = R.id.noticeCard;
    private static final long DURATION_SHORT_MS = 2400L;
    private static final long DURATION_LONG_MS = 3500L;
    private static final Handler MAIN_HANDLER = new Handler(Looper.getMainLooper());

    private AppNotice() {}

    public static void success(Activity activity, String message) {
        show(activity, message, Type.SUCCESS, DURATION_SHORT_MS, 0, null, null);
    }

    public static void info(Activity activity, String message) {
        show(activity, message, Type.INFO, DURATION_SHORT_MS, 0, null, null);
    }

    public static void warning(Activity activity, String message) {
        show(activity, message, Type.WARNING, DURATION_LONG_MS, 0, null, null);
    }

    public static void error(Activity activity, String message) {
        show(activity, message, Type.ERROR, DURATION_LONG_MS, 0, null, null);
    }

    public static void success(Activity activity, String message, int bottomOffsetDp) {
        show(activity, message, Type.SUCCESS, DURATION_SHORT_MS, bottomOffsetDp, null, null);
    }

    public static void info(Activity activity, String message, int bottomOffsetDp) {
        show(activity, message, Type.INFO, DURATION_SHORT_MS, bottomOffsetDp, null, null);
    }

    public static void warning(Activity activity, String message, int bottomOffsetDp) {
        show(activity, message, Type.WARNING, DURATION_LONG_MS, bottomOffsetDp, null, null);
    }

    public static void error(Activity activity, String message, int bottomOffsetDp) {
        show(activity, message, Type.ERROR, DURATION_LONG_MS, bottomOffsetDp, null, null);
    }

    public static void show(Activity activity, String message, Type type,
                            long durationMs, int bottomOffsetDp,
                            String actionLabel, Runnable actionCallback) {
        if (activity == null || message == null || message.trim().isEmpty()) return;
        if (Looper.myLooper() != Looper.getMainLooper()) {
            MAIN_HANDLER.post(() -> show(
                    activity, message, type, durationMs, bottomOffsetDp, actionLabel, actionCallback));
            return;
        }
        if (activity.isFinishing() || activity.isDestroyed()) {
            return;
        }

        ViewGroup content = activity.findViewById(android.R.id.content);
        if (content == null) {
            Toast.makeText(activity, message, Toast.LENGTH_SHORT).show();
            return;
        }

        // Gỡ thông báo cũ ngay nếu đang hiện để tránh chồng chéo
        View previous = content.findViewWithTag(TAG_NOTICE);
        if (previous != null) {
            Object pending = previous.getTag(R.id.noticeMessage);
            if (pending instanceof Runnable) {
                MAIN_HANDLER.removeCallbacks((Runnable) pending);
            }
            previous.animate().cancel();
            content.removeView(previous);
        }

        View notice = LayoutInflater.from(activity).inflate(R.layout.view_app_notice, content, false);
        notice.setTag(TAG_NOTICE);

        View iconBg = notice.findViewById(R.id.noticeIconBg);
        ImageView icon = notice.findViewById(R.id.noticeIcon);
        TextView tvMessage = notice.findViewById(R.id.noticeMessage);
        TextView tvAction = notice.findViewById(R.id.noticeAction);

        int accentColor = ContextCompat.getColor(activity, type.colorRes);
        iconBg.setBackgroundTintList(ColorStateList.valueOf(accentColor));
        icon.setImageResource(type.iconRes);
        tvMessage.setText(message);

        Runnable dismissRunnable = () -> dismissView(content, notice);
        notice.setTag(R.id.noticeMessage, dismissRunnable);

        if (actionLabel != null && !actionLabel.isEmpty() && actionCallback != null) {
            tvAction.setVisibility(View.VISIBLE);
            tvAction.setText(actionLabel);
            tvAction.setTextColor(accentColor);
            tvAction.setOnClickListener(v -> {
                dismissView(content, notice);
                actionCallback.run();
            });
        } else {
            tvAction.setVisibility(View.GONE);
        }

        notice.setOnClickListener(v -> dismissView(content, notice));

        float density = activity.getResources().getDisplayMetrics().density;
        int sideMargin = Math.round(16 * density);
        int baseBottom = Math.round((16 + bottomOffsetDp) * density);
        int navInset = 0;
        WindowInsetsCompat insets = ViewCompat.getRootWindowInsets(content);
        if (insets != null) {
            navInset = Math.max(
                    insets.getInsets(WindowInsetsCompat.Type.navigationBars()).bottom,
                    insets.getInsets(WindowInsetsCompat.Type.ime()).bottom);
        }

        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        params.leftMargin = sideMargin;
        params.rightMargin = sideMargin;
        params.bottomMargin = baseBottom + navInset;

        notice.setAlpha(0f);
        notice.setTranslationY(24 * density);
        content.addView(notice, params);

        notice.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(220)
                .setInterpolator(new DecelerateInterpolator())
                .start();

        MAIN_HANDLER.postDelayed(dismissRunnable, durationMs);
    }

    private static void dismissView(ViewGroup content, View notice) {
        Object pending = notice.getTag(R.id.noticeMessage);
        if (pending instanceof Runnable) {
            MAIN_HANDLER.removeCallbacks((Runnable) pending);
            notice.setTag(R.id.noticeMessage, null);
        }
        if (notice.getParent() != content) return;

        float density = notice.getResources().getDisplayMetrics().density;
        notice.animate()
                .alpha(0f)
                .translationY(16 * density)
                .setDuration(170)
                .setInterpolator(new AccelerateInterpolator())
                .withEndAction(() -> content.removeView(notice))
                .start();
    }
}
