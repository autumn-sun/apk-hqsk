package gc.cp.jsj.ads.demo.ui;

import android.app.*;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.AppServices;
import gc.cp.jsj.ads.core.AdSdkState;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.core.*;
import gc.cp.jsj.ads.demo.gromore.DemoRequests;
import gc.cp.jsj.logging.AppLog;

/** Disposable manual showcase. Never launched automatically and never updates the global risk result. */
public final class AdDemoActivity extends Activity implements DemoAdSession.Observer {
    public static final String EXTRA_FORMAT = "demo_ad_format";
    public static final String EXTRA_SCENE = "demo_ad_scene";
    private final Handler main = new Handler(Looper.getMainLooper());
    private DemoAdFormat format;
    private String scene;
    private String codeId = "";
    private DemoAdSession session;
    private FrameLayout adContainer;
    private SplashDemoLayout splashLayout;
    private TextView status, detail;
    private Button retry;
    private AlertDialog errorDialog;
    private final StringBuilder log = new StringBuilder();
    private boolean foreground, destroyed;
    private Runnable firstLayout;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        try {
            scene = getIntent().getStringExtra(EXTRA_SCENE);
            if (scene == null || scene.isBlank()) {
                format = DemoAdFormat.valueOf(getIntent().getStringExtra(EXTRA_FORMAT)); scene = format.scene;
            } else {
                var slot = AppServices.from(this).adConfig.current().placements().get(scene);
                format = slot == null ? null : DemoAdFormat.fromType(scene, slot.type);
                if (format == null) throw new IllegalArgumentException("Placement type unavailable");
            }
        }
        catch (RuntimeException error) { Toast.makeText(this, "广告类型无效", Toast.LENGTH_SHORT).show(); finish(); return; }
        codeId = format.codeId(this, scene);
        buildUi();
        if (state == null) {
            // A one-shot layout listener gives SDKs the actual container size rather than a 1px placeholder.
            firstLayout = this::load;
            adContainer.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override public void onLayoutChange(View view, int l, int t, int r, int b, int ol, int ot, int or, int ob) {
                    if (r <= l || b <= t || firstLayout == null) return;
                    Runnable action = firstLayout; firstLayout = null; view.removeOnLayoutChangeListener(this); main.post(action);
                }
            });
        } else status.setText("页面已恢复，点击重新加载开始新的一次测试");
    }
    private void buildUi() {
        LinearLayout page = new LinearLayout(this); page.setOrientation(LinearLayout.VERTICAL); page.setBackgroundColor(0xfff5f5f2);
        adContainer = new FrameLayout(this); adContainer.setBackgroundColor(Color.WHITE);
        if (format == DemoAdFormat.SPLASH) {
            splashLayout = new SplashDemoLayout(this, adContainer, page); setContentView(splashLayout);
        } else {
            setContentView(page);
            // Other formats retain the diagnostic page with an embedded ad area.
            if (android.os.Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
            page.setOnApplyWindowInsetsListener((view, insets) -> {
                if (android.os.Build.VERSION.SDK_INT >= 30) {
                    var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                    page.setPadding(safe.left, safe.top, safe.right, safe.bottom);
                } else page.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(),
                        insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
                return insets;
            });
        }
        page.addView(text(format.label + "广告 Demo", 20));
        var risk = AppServices.from(this).risk.result;
        page.addView(text("广告位：" + scene + " · " + format.label + "\n代码位：" + codeId
                + "\n仅此 Demo 绕过风控 · 当前结果：" + risk.status, 12));
        LinearLayout controls = new LinearLayout(this);
        retry = new Button(this); retry.setText("重新加载"); retry.setOnClickListener(view -> load());
        Button back = new Button(this); back.setText("返回首页"); back.setOnClickListener(view -> finish());
        controls.addView(back, new LinearLayout.LayoutParams(0, dp(48), 1));
        controls.addView(retry, new LinearLayout.LayoutParams(0, dp(48), 1)); page.addView(controls);
        status = text("准备加载", 14); page.addView(status);
        if (splashLayout == null) page.addView(adContainer, new LinearLayout.LayoutParams(-1, 0, 1));
        detail = text("", 11); detail.setTextIsSelectable(true);
        ScrollView logs = new ScrollView(this); logs.addView(detail);
        page.addView(logs, new LinearLayout.LayoutParams(-1, dp(110)));
    }
    private void load() {
        if (destroyed || isFinishing()) return;
        if (splashLayout != null) splashLayout.showDiagnostics(true);
        firstLayout = null;
        if (adContainer.getWidth() <= 0 || adContainer.getHeight() <= 0) {
            failure("布局", -10008, "广告容器尚未完成布局，请稍后重试"); return;
        }
        if (session != null) { session.close(); session = null; }
        if (errorDialog != null) { errorDialog.dismiss(); errorDialog = null; }
        adContainer.removeAllViews();
        AdSdkState sdk = AppServices.from(this).adSdk.state();
        if (!sdk.ready()) {
            failure("SDK 初始化", sdk.status() == AdSdkState.Status.FAILED ? sdk.errorCode() : -10000,
                    "SDK 状态=" + sdk.status() + (sdk.message().isBlank() ? "，尚未就绪，请稍后重试" : "\n" + sdk.message()));
            return;
        }
        log.setLength(0);
        codeId = format.codeId(this, scene);
        if (codeId.isEmpty()) {
            failure("配置", -10009, "config.adConfig 未启用、类型已变化或未配置 " + scene); return;
        }
        try {
            session = new DemoAdSession(DemoRequests.create(format, scene, this, adContainer), main::post,
                    (delay, action) -> { main.postDelayed(action, delay); return () -> main.removeCallbacks(action); }, this,
                    AppServices.from(this).adTracker.newRequest(codeId, scene, true));
            session.start(); if (foreground) session.resume();
        } catch (RuntimeException | LinkageError error) { failure("请求", -10002, error.toString()); }
    }
    @Override public void status(DemoAdSession.State state, String message) {
        if (destroyed) return;
        if (splashLayout != null) splashLayout.showDiagnostics(state != DemoAdSession.State.SHOW_REQUESTED
                && state != DemoAdSession.State.SHOWING);
        status.setText(message); retry.setEnabled(state == DemoAdSession.State.SHOWING || state == DemoAdSession.State.CLOSED);
        append(state + " · " + message);
    }
    @Override public void failure(String stage, int code, String reason) {
        if (destroyed || isFinishing()) return;
        if (splashLayout != null) splashLayout.showDiagnostics(true);
        String message = format.label + " · " + stage + "失败\n代码位：" + codeId + "\n错误码：" + code + "\n原因：" + reason;
        status.setText(stage + "失败（" + code + "）"); retry.setEnabled(true); append(message);
        AppLog.e(AppLog.Category.ADS_DEMO, "demo.failure", message);
        if (errorDialog != null) errorDialog.dismiss();
        String visible = message.length() > 12000 ? message.substring(0, 12000) + "\n…完整内容见日志或点击复制" : message;
        errorDialog = new AlertDialog.Builder(this).setTitle("广告测试失败").setMessage(visible)
                .setPositiveButton("知道了", null).setNeutralButton("复制详情", (dialog, which) -> {
                    ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
                    clipboard.setPrimaryClip(ClipData.newPlainText("广告 Demo 错误", message));
                }).show();
    }
    private void append(String message) {
        AppLog.d(AppLog.Category.ADS_DEMO, "demo." + format.name().toLowerCase(java.util.Locale.ROOT),
                "codeId=" + codeId + " " + message);
        log.append(message).append('\n');
        if (log.length() > 12000) log.delete(0, log.length() - 12000);
        detail.setText(log.toString());
    }
    private TextView text(String message, int size) {
        TextView view = new TextView(this); view.setText(message); view.setTextSize(size); view.setTextColor(0xff202e29);
        view.setPadding(dp(14), dp(6), dp(14), dp(6)); return view;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
    @Override protected void onResume() {
        super.onResume(); foreground = true;
        if (splashLayout != null) SplashDemoLayout.enterFullscreen(this);
        if (session != null) session.resume();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus && splashLayout != null) SplashDemoLayout.enterFullscreen(this);
    }
    @Override protected void onPause() { foreground = false; if (session != null) session.pause(); super.onPause(); }
    @Override protected void onDestroy() {
        destroyed = true; firstLayout = null; main.removeCallbacksAndMessages(null);
        if (session != null) session.close(); if (errorDialog != null) errorDialog.dismiss(); super.onDestroy();
    }
}
