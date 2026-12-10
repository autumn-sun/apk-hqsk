package gc.cp.jsj.ads.demo.ui;

import android.app.Activity;
import android.graphics.Color;
import android.os.Build;
import android.view.*;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** A full-window ad surface. Debug controls overlay it only while no ad is being shown. */
final class SplashDemoLayout extends FrameLayout {
    private final LinearLayout diagnostics;

    SplashDemoLayout(Activity activity, FrameLayout adContainer, LinearLayout diagnostics) {
        super(activity); this.diagnostics = diagnostics; setBackgroundColor(Color.WHITE);
        addView(adContainer, new FrameLayout.LayoutParams(-1, -1));
        addView(diagnostics, new FrameLayout.LayoutParams(-1, -2, Gravity.TOP));
        setOnApplyWindowInsetsListener((view, insets) -> {
            // Only the temporary control panel avoids bars/notches. The ad never receives padding.
            int left, top, right;
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                left = safe.left; top = safe.top; right = safe.right;
            } else {
                left = insets.getSystemWindowInsetLeft(); top = insets.getSystemWindowInsetTop(); right = insets.getSystemWindowInsetRight();
                var cutout = insets.getDisplayCutout();
                if (cutout != null) {
                    left = Math.max(left, cutout.getSafeInsetLeft()); top = Math.max(top, cutout.getSafeInsetTop());
                    right = Math.max(right, cutout.getSafeInsetRight());
                }
            }
            FrameLayout.LayoutParams panel = (FrameLayout.LayoutParams) diagnostics.getLayoutParams();
            panel.leftMargin = left; panel.topMargin = top; panel.rightMargin = right; diagnostics.setLayoutParams(panel);
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets().consumeDisplayCutout();
        });
        WindowManager.LayoutParams window = activity.getWindow().getAttributes();
        window.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        activity.getWindow().setAttributes(window);
        enterFullscreen(activity);
    }

    void showDiagnostics(boolean visible) { diagnostics.setVisibility(visible ? View.VISIBLE : View.GONE); }

    @SuppressWarnings("deprecation")
    static void enterFullscreen(Activity activity) {
        Window window = activity.getWindow();
        // onCreate can reach this before setContentView; install the decor before querying its controller.
        View decor = window.getDecorView();
        if (Build.VERSION.SDK_INT >= 30) {
            window.setDecorFitsSystemWindows(false);
            WindowInsetsController controller = decor.getWindowInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }
}
