package com.example.mediacatalog.util;

import android.graphics.Color;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;

import androidx.activity.ComponentActivity;
import androidx.activity.EdgeToEdge;
import androidx.activity.SystemBarStyle;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

/**
 * Hỗ trợ Edge-to-Edge cho Android 15/16 (targetSdk 36) mà không để thanh công cụ
 * hoặc thanh điều hướng bị đè vào thanh trạng thái / thanh cử chỉ hệ thống.
 */
public final class EdgeToEdgeHelper {

    private EdgeToEdgeHelper() {}

    public static void apply(ComponentActivity activity, View topView) {
        ViewGroup content = activity.findViewById(android.R.id.content);
        View bottomView = (content != null && content.getChildCount() > 0)
                ? content.getChildAt(0)
                : topView;
        apply(activity, topView, bottomView);
    }

    /**
     * Bật Edge-to-Edge với icon thanh trạng thái sáng (phù hợp toolbar màu xanh @color/primary),
     * cộng padding insets an toàn cho topView (trên) và bottomView (dưới), không nhân đôi left/right.
     */
    public static void apply(ComponentActivity activity, View topView, View bottomView) {
        EdgeToEdge.enable(
                activity,
                SystemBarStyle.dark(Color.TRANSPARENT),
                SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT)
        );

        final boolean topInsideBottom = topView != bottomView && isDescendantOf(topView, bottomView);

        final int topBaseL = topView.getPaddingLeft();
        final int topBaseT = topView.getPaddingTop();
        final int topBaseR = topView.getPaddingRight();
        final int topBaseB = topView.getPaddingBottom();

        final int botBaseL = bottomView.getPaddingLeft();
        final int botBaseT = bottomView.getPaddingTop();
        final int botBaseR = bottomView.getPaddingRight();
        final int botBaseB = bottomView.getPaddingBottom();

        View root = activity.getWindow().getDecorView();
        ViewCompat.setOnApplyWindowInsetsListener(root, (v, windowInsets) -> {
            Insets bars = windowInsets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());

            if (topView == bottomView) {
                topView.setPadding(
                        topBaseL + bars.left,
                        topBaseT + bars.top,
                        topBaseR + bars.right,
                        topBaseB + bars.bottom
                );
            } else if (topInsideBottom) {
                topView.setPadding(topBaseL, topBaseT + bars.top, topBaseR, topBaseB);
                bottomView.setPadding(
                        botBaseL + bars.left,
                        botBaseT,
                        botBaseR + bars.right,
                        botBaseB + bars.bottom
                );
            } else {
                topView.setPadding(
                        topBaseL + bars.left,
                        topBaseT + bars.top,
                        topBaseR + bars.right,
                        topBaseB
                );
                bottomView.setPadding(
                        botBaseL + bars.left,
                        botBaseT,
                        botBaseR + bars.right,
                        botBaseB + bars.bottom
                );
            }
            return windowInsets;
        });
        ViewCompat.requestApplyInsets(root);
    }

    private static boolean isDescendantOf(View child, View potentialAncestor) {
        ViewParent parent = child.getParent();
        while (parent != null) {
            if (parent == potentialAncestor) return true;
            parent = parent.getParent();
        }
        return false;
    }
}
