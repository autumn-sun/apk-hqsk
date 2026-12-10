package gc.cp.jsj.ads.demo;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.ui.AdDemoActivity;

/** App-local floating entry; deliberately needs no SYSTEM_ALERT_WINDOW permission. */
public final class AdDemoEntry implements AutoCloseable {
    private final Activity activity;
    private final FrameLayout root;
    private final TextView bubble;
    private final FrameLayout.LayoutParams size;
    private AlertDialog picker;
    private float downX, downY;
    private int startTop, startRight, safeTop, safeRight, safeLeft, safeBottom;
    private boolean moved;

    public static AdDemoEntry attach(Activity activity, FrameLayout root) { return new AdDemoEntry(activity, root); }
    private AdDemoEntry(Activity activity, FrameLayout root) {
        this.activity = activity; this.root = root;
        bubble = new TextView(activity); bubble.setText("广告\nDemo"); bubble.setTextSize(13);
        bubble.setTextColor(Color.WHITE); bubble.setGravity(Gravity.CENTER); bubble.setElevation(dp(8));
        bubble.setContentDescription("广告 Demo，点击选择类型，拖动调整位置");
        GradientDrawable background = new GradientDrawable(); background.setColor(0xeeec773b); background.setCornerRadius(dp(30));
        bubble.setBackground(background); bubble.setClickable(true); bubble.setFocusable(true);
        size = new FrameLayout.LayoutParams(dp(60), dp(60), Gravity.TOP | Gravity.END);
        size.topMargin = dp(110); size.rightMargin = dp(14); root.addView(bubble, size);
        bubble.setOnClickListener(view -> openPicker());
        bubble.setOnTouchListener((view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN -> {
                    downX = event.getRawX(); downY = event.getRawY(); startTop = size.topMargin; startRight = size.rightMargin; moved = false;
                    return true;
                }
                case MotionEvent.ACTION_MOVE -> {
                    float dx = event.getRawX() - downX, dy = event.getRawY() - downY;
                    moved |= Math.hypot(dx, dy) > ViewConfiguration.get(activity).getScaledTouchSlop();
                    if (moved) {
                        size.topMargin = startTop + Math.round(dy); size.rightMargin = startRight - Math.round(dx);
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
        if (activity.isFinishing() || activity.isDestroyed() || picker != null) return;
        DemoAdFormat[] formats = DemoAdFormat.values();
        String[] labels = new String[formats.length];
        for (int i = 0; i < formats.length; i++) {
            String codeId = formats[i].codeId(activity);
            labels[i] = formats[i].label + "  ·  " + (codeId.isEmpty() ? "未配置或已关闭" : codeId);
        }
        picker = new AlertDialog.Builder(activity).setTitle("广告 Demo · 仅此测试绕过风控")
                .setItems(labels, (dialog, which) -> activity.startActivity(new Intent(activity, AdDemoActivity.class)
                        .putExtra(AdDemoActivity.EXTRA_FORMAT, formats[which].name())))
                .setNegativeButton("取消", null).create();
        picker.setOnDismissListener(dialog -> picker = null); picker.show();
    }
    public void setHomeVisible(boolean visible) { bubble.setVisibility(visible ? View.VISIBLE : View.GONE); }
    public void applyInsets(int left, int top, int right, int bottom) {
        size.topMargin += top - safeTop; size.rightMargin += right - safeRight;
        safeTop = top; safeRight = right; safeLeft = left; safeBottom = bottom; clamp(); bubble.setLayoutParams(size);
    }
    private void clamp() {
        size.topMargin = Math.max(safeTop + dp(8), Math.min(size.topMargin,
                Math.max(safeTop + dp(8), root.getHeight() - safeBottom - dp(130))));
        size.rightMargin = Math.max(safeRight + dp(8), Math.min(size.rightMargin,
                Math.max(safeRight + dp(8), root.getWidth() - safeLeft - dp(68))));
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    @Override public void close() { if (picker != null) picker.dismiss(); root.removeView(bubble); }
}
