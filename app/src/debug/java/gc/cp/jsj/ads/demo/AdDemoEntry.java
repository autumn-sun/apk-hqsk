package gc.cp.jsj.ads.demo;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.AppServices;
import gc.cp.jsj.ads.demo.config.DemoAdPlacement;
import gc.cp.jsj.ads.demo.ui.AdDemoPicker;
import gc.cp.jsj.ads.demo.ui.AdDemoActivity;
import gc.cp.jsj.ads.preview.GromorePreviewEntry;

/** App-local floating entry; deliberately needs no SYSTEM_ALERT_WINDOW permission. */
public final class AdDemoEntry implements AutoCloseable {
    private final Activity activity;
    private final FrameLayout root;
    private final TextView bubble;
    private final FrameLayout.LayoutParams size;
    private Dialog picker;
    private final View.OnLayoutChangeListener rootLayout;
    private float downX, downY;
    private int startBottom, startRight, safeTop, safeRight, safeLeft, safeBottom;
    private boolean moved, dragged;

    public static AdDemoEntry attach(Activity activity, FrameLayout root) { return new AdDemoEntry(activity, root); }
    private AdDemoEntry(Activity activity, FrameLayout root) {
        this.activity = activity; this.root = root;
        bubble = (TextView) activity.getLayoutInflater().inflate(R.layout.ad_demo_bubble, root, false);
        size = new FrameLayout.LayoutParams(dp(56), dp(56), Gravity.BOTTOM | Gravity.END);
        updatePosition(); root.addView(bubble, size);
        rootLayout = (view, l, t, r, b, ol, ot, or, ob) -> updatePosition();
        root.addOnLayoutChangeListener(rootLayout);
        bubble.setOnClickListener(view -> openPicker());
        bubble.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    downX = event.getRawX(); downY = event.getRawY(); startBottom = size.bottomMargin; startRight = size.rightMargin; moved = false;
                    return true;
                }
                case MotionEvent.ACTION_MOVE -> {
                    float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                    moved |= Math.hypot(dx, dy) > ViewConfiguration.get(activity).getScaledTouchSlop();
                    if (moved) {
                        dragged = true;
                        size.bottomMargin = startBottom - Math.round(dy); size.rightMargin = startRight - Math.round(dx);
                        clamp(); bubble.setLayoutParams(size);
                    }
                    return true;
                }
                case MotionEvent.ACTION_UP -> { if (!moved) view.performClick(); return true; }
                case MotionEvent.ACTION_CANCEL -> { return true; }
                default -> { return false; }
            }
        });
    }
    private void openPicker() {
        if (activity.isFinishing() || activity.isDestroyed() || picker != null && picker.isShowing()) return;
        Dialog shown = AdDemoPicker.show(activity, DemoAdPlacement.from(AppServices.from(activity).adConfig.current()),
                placement -> activity.startActivity(new Intent(activity, AdDemoActivity.class)
                        .putExtra(AdDemoActivity.EXTRA_SCENE, placement.scene())
                        .putExtra(AdDemoActivity.EXTRA_FORMAT, placement.format().name())),
                () -> GromorePreviewEntry.open(activity));
        picker = shown;
        shown.setOnDismissListener(dialog -> { if (picker == shown) picker = null; });
    }
    public void setHomeVisible(boolean visible) {
        bubble.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (!visible && picker != null) picker.dismiss();
    }
    public void applyInsets(int left, int top, int right, int bottom) {
        boolean changed = safeTop != top || safeRight != right || safeLeft != left || safeBottom != bottom;
        if (dragged) { size.bottomMargin += bottom - safeBottom; size.rightMargin += right - safeRight; }
        safeTop = top; safeRight = right; safeLeft = left; safeBottom = bottom; updatePosition();
        if (changed) bubble.requestLayout();
    }
    private void updatePosition() {
        int bottom = size.bottomMargin, right = size.rightMargin;
        if (!dragged) { size.bottomMargin = minimumBottom(); size.rightMargin = safeRight + dp(14); }
        clamp();
        if (bottom != size.bottomMargin || right != size.rightMargin) bubble.setLayoutParams(size);
    }
    private int minimumBottom() {
        View tabs = root.findViewWithTag("ad_demo_bottom_bar");
        int height = tabs != null && tabs.getHeight() > 0 ? tabs.getHeight() : dp(62);
        return safeBottom + height + dp(13);
    }
    private void clamp() {
        if (root.getHeight() > 0) size.bottomMargin = Math.max(minimumBottom(), Math.min(size.bottomMargin,
                Math.max(minimumBottom(), root.getHeight() - safeTop - size.height - dp(8))));
        if (root.getWidth() <= 0) return;
        size.rightMargin = Math.max(safeRight + dp(8), Math.min(size.rightMargin,
                Math.max(safeRight + dp(8), root.getWidth() - safeLeft - size.width - dp(8))));
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    @Override public void close() {
        root.removeOnLayoutChangeListener(rootLayout);
        if (picker != null) picker.dismiss(); root.removeView(bubble);
    }
}
