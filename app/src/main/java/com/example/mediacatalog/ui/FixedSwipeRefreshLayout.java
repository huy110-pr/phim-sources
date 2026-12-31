package com.example.mediacatalog.ui;

import android.content.Context;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.WebView;

import androidx.swiperefreshlayout.widget.SwipeRefreshLayout;

/**
 * SwipeRefreshLayout fix cho WebView:
 * - Luôn theo dõi đúng WebView của tab hiện tại (tránh giữ tham chiếu tab cũ đã destroy)
 * - Chỉ cho phép kéo làm mới khi WebView đang ở đầu trang
 */
public class FixedSwipeRefreshLayout extends SwipeRefreshLayout {

    private WebView targetWebView;
    private float startY = 0;
    private boolean isDraggingDown = false;

    public FixedSwipeRefreshLayout(Context context) {
        super(context);
    }

    public FixedSwipeRefreshLayout(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    /** Cập nhật WebView hiện tại mỗi khi WebViewActivity chuyển hoặc đóng tab. */
    public void setTargetWebView(WebView webView) {
        this.targetWebView = webView;
    }

    private WebView resolveWebView() {
        if (targetWebView != null && targetWebView.getParent() != null) {
            return targetWebView;
        }
        return findWebView(this);
    }

    private WebView findWebView(View view) {
        if (view instanceof WebView) return (WebView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                WebView result = findWebView(group.getChildAt(i));
                if (result != null) return result;
            }
        }
        return null;
    }

    @Override
    public boolean canChildScrollUp() {
        WebView wv = resolveWebView();
        if (wv != null) {
            return wv.canScrollVertically(-1) || wv.getScrollY() > 0;
        }
        return super.canChildScrollUp();
    }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                startY = ev.getY();
                isDraggingDown = false;
                break;
            case MotionEvent.ACTION_MOVE:
                float currentY = ev.getY();
                if (currentY > startY) {
                    isDraggingDown = true;
                } else if (currentY < startY) {
                    isDraggingDown = false;
                    return false;
                }
                break;
        }

        if (canChildScrollUp()) {
            return false;
        }

        if (isDraggingDown) {
            return super.onInterceptTouchEvent(ev);
        }

        return super.onInterceptTouchEvent(ev);
    }
}
