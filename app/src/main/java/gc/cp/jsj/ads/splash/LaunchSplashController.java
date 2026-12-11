package gc.cp.jsj.ads.splash;

import android.app.Activity;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.view.WindowManager;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.ad.MediationAdSlot;
import gc.cp.jsj.R;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.ads.tracking.AdTrackingContext;
import gc.cp.jsj.ads.gromore.GromoreAdMetadata;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Set;
import java.util.function.Consumer;

/** One launch advertisement. Owns its full-window surface, deadlines and all late SDK callbacks. */
public final class LaunchSplashController implements AutoCloseable {
    private static final int LOAD_TIMEOUT_MS = 8000;
    private final Activity activity;
    private final FrameLayout surface;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Consumer<String> complete;
    private final String codeId;
    private final AdTrackingContext tracking;
    private final int previousUiFlags, previousWindowFlags, previousCutoutMode;
    private final Set<CSJSplashAd> released = Collections.newSetFromMap(new IdentityHashMap<>());
    private CSJSplashAd ad;
    private boolean resumed, loaded, rendered, attached;
    private volatile boolean finished, loadSucceeded;
    private volatile long requestedAt;
    private final Runnable loadTimeout = () -> fail(loadSucceeded ? "渲染" : "加载", -10001,
            "开屏广告 8 秒内未完成加载和渲染；已收到加载成功回调=" + loadSucceeded + "，渲染成功=" + rendered);
    private final Runnable showTimeout = () -> fail("展示", -10003, "开屏广告未返回展示回调");
    private final ViewTreeObserver.OnPreDrawListener layout = this::beforeDraw;

    public LaunchSplashController(Activity activity, FrameLayout parent, String codeId,
                                  boolean resumed, Consumer<String> complete) {
        this(activity, parent, codeId, resumed, complete, AdTrackingContext.none());
    }

    public LaunchSplashController(Activity activity, FrameLayout parent, String codeId,
                                  boolean resumed, Consumer<String> complete, AdTrackingContext tracking) {
        this.activity = activity; this.codeId = codeId; this.resumed = resumed; this.complete = complete;
        this.tracking = tracking;
        previousUiFlags = activity.getWindow().getDecorView().getSystemUiVisibility();
        previousWindowFlags = activity.getWindow().getAttributes().flags;
        previousCutoutMode = activity.getWindow().getAttributes().layoutInDisplayCutoutMode;
        surface = (FrameLayout) activity.getLayoutInflater().inflate(R.layout.launch_splash, parent, false);
        parent.addView(surface);
    }

    public void start() {
        fullscreen();
        surface.getViewTreeObserver().addOnPreDrawListener(layout);
        main.postDelayed(loadTimeout, LOAD_TIMEOUT_MS);
        surface.requestLayout();
    }

    private boolean beforeDraw() {
        if (finished || !resumed || surface.getWidth() <= 0 || surface.getHeight() <= 0) return true;
        surface.getViewTreeObserver().removeOnPreDrawListener(layout);
        if (loaded) return true;
        loaded = true;
        requestedAt = SystemClock.elapsedRealtime();
        float density = activity.getResources().getDisplayMetrics().density;
        AdSlot slot = new AdSlot.Builder().setCodeId(codeId).setAdCount(1)
                .setOrientation(TTAdConstant.ORIENTATION_VERTICAL)
                .setImageAcceptedSize(surface.getWidth(), surface.getHeight())
                .setExpressViewAcceptedSize(surface.getWidth() / density, surface.getHeight() / density)
                .setMediationAdSlot(new MediationAdSlot.Builder()
                        .setExtraObject("show_adn_load_error_detail", true).build()).build();
        AppLog.d(AppLog.Category.ADS_SPLASH, "splash.load", "codeId=" + codeId
                + " size=" + surface.getWidth() + "x" + surface.getHeight());
        try {
            tracking.requested();
            TTAdNative loader = TTAdSdk.getAdManager().createAdNative(activity);
            trace("splash.loader.created", "");
            loader.loadSplashAd(slot, new TTAdNative.CSJSplashAdListener() {
                @Override public void onSplashLoadSuccess(CSJSplashAd value) {
                    loadSucceeded = true;
                    trace("splash.sdk.loaded", "adPresent=" + (value != null));
                    deliver(() -> {
                        if (value == null) { fail("加载", -10004, "SDK 返回空开屏广告", false); return; }
                        if (!rendered) ad = value;
                        var metadata = GromoreAdMetadata.read(value::getMediationManager, false);
                        tracking.loaded(metadata.ecpm(), metadata.sdkName());
                    }, value);
                }
                @Override public void onSplashRenderSuccess(CSJSplashAd value) {
                    trace("splash.sdk.rendered", "adPresent=" + (value != null));
                    deliver(() -> {
                        ad = value;
                        if (ad == null) { fail("渲染", -10004, "SDK 返回空开屏广告", true); return; }
                        var metadata = GromoreAdMetadata.read(value::getMediationManager, false);
                        tracking.loaded(metadata.ecpm(), metadata.sdkName());
                        rendered = true; main.removeCallbacks(loadTimeout); showIfReady();
                    }, value);
                }
                @Override public void onSplashLoadFail(CSJAdError error) {
                    traceError("加载", error);
                    deliver(() -> sdkFailure("加载", error, false), null);
                }
                @Override public void onSplashRenderFail(CSJSplashAd value, CSJAdError error) {
                    traceError("渲染", error);
                    deliver(() -> { ad = value; sdkFailure("渲染", error, true); }, value);
                }
            }, LOAD_TIMEOUT_MS);
            trace("splash.load.return", "");
        } catch (RuntimeException | LinkageError error) { fail("加载", -10002, error.toString(), false); }
        return true;
    }

    private void deliver(Runnable action, CSJSplashAd value) {
        activity.runOnUiThread(() -> {
            if (finished || activity.isDestroyed() || activity.isFinishing()) {
                trace("splash.callback.ignored", "adPresent=" + (value != null));
                release(value); return;
            }
            try { action.run(); }
            catch (RuntimeException | LinkageError error) { fail("回调", -10002, error.toString()); }
        });
    }

    private void sdkFailure(String stage, CSJAdError error, boolean duringPresentation) {
        fail(stage, error == null ? -10004 : error.getCode(), error == null ? "SDK 未提供错误信息" : error.getMsg(), duringPresentation);
    }

    private void trace(String event, String detail) {
        AppLog.d(AppLog.Category.ADS_SPLASH, event, "codeId=" + codeId
                + " elapsedMs=" + (SystemClock.elapsedRealtime() - requestedAt)
                + " finished=" + finished + " thread=" + Thread.currentThread().getName() + " " + detail);
    }

    private void traceError(String stage, CSJAdError error) {
        trace("splash.sdk.failure", "stage=" + stage + " code=" + (error == null ? -10004 : error.getCode())
                + " message=" + (error == null ? "SDK 未提供错误信息" : error.getMsg()));
    }

    private void showIfReady() {
        if (finished || !resumed || !rendered || attached) return;
        try {
            ad.setSplashAdListener(new CSJSplashAd.SplashAdListener() {
                @Override public void onSplashAdShow(CSJSplashAd value) {
                    deliver(() -> {
                        main.removeCallbacks(showTimeout);
                        var metadata = GromoreAdMetadata.read(value::getMediationManager, true);
                        tracking.shown(metadata.ecpm(), metadata.sdkName());
                        AppLog.d(AppLog.Category.ADS_SPLASH, "splash.shown", "codeId=" + codeId);
                    }, value);
                }
                @Override public void onSplashAdClick(CSJSplashAd value) {
                    deliver(tracking::clicked, value);
                    AppLog.d(AppLog.Category.ADS_SPLASH, "splash.clicked", "codeId=" + codeId);
                }
                @Override public void onSplashAdClose(CSJSplashAd value, int type) {
                    trace("splash.sdk.closed", "type=" + type);
                    deliver(() -> finish(""), value);
                }
            });
            View view = ad.getSplashView();
            if (view == null) { fail("展示", -10004, "SDK 返回空开屏视图"); return; }
            if (view.getParent() instanceof ViewGroup parent) parent.removeView(view);
            attached = true;
            trace("splash.show.requested", "");
            main.postDelayed(showTimeout, 10_000);
            fullscreen();
            surface.addView(view, new FrameLayout.LayoutParams(-1, -1));
        } catch (RuntimeException | LinkageError error) { fail("展示", -10002, error.toString()); }
    }

    private void fail(String stage, int code, String reason) {
        fail(stage, code, reason, loadSucceeded || rendered || attached);
    }

    private void fail(String stage, int code, String reason, boolean duringPresentation) {
        if (finished) return;
        if (duringPresentation && ad != null) {
            tracking.source(GromoreAdMetadata.read(ad::getMediationManager, false).sdkName());
        }
        tracking.failed(stage, code, reason, duringPresentation);
        finish("开屏" + stage + "失败\n代码位：" + codeId + "\n错误码：" + code + "\n原因：" + reason);
    }

    private void finish(String error) {
        if (finished) return;
        close();
        if (!error.isEmpty()) AppLog.e(AppLog.Category.ADS_SPLASH, "splash.failure", error);
        complete.accept(error);
    }

    public void resume() { resumed = true; if (!finished) { surface.requestLayout(); showIfReady(); } }
    public void pause() { resumed = false; }
    public void focusChanged(boolean focused) { if (focused && !finished) fullscreen(); }

    @SuppressWarnings("deprecation") private void fullscreen() {
        activity.getWindow().getAttributes().layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
        activity.getWindow().setAttributes(activity.getWindow().getAttributes());
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = activity.getWindow().getDecorView().getWindowInsetsController();
            if (controller != null) {
                controller.setSystemBarsBehavior(WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE);
                controller.hide(WindowInsets.Type.systemBars());
            }
        } else {
            activity.getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);
            activity.getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        }
    }

    private void release(CSJSplashAd value) {
        if (value == null || !released.add(value)) return;
        try { if (value.getMediationManager() != null) value.getMediationManager().destroy(); }
        catch (RuntimeException | LinkageError error) { AppLog.w(AppLog.Category.ADS_SPLASH, "splash.cleanup", error.toString()); }
    }

    @Override @SuppressWarnings("deprecation") public void close() {
        if (finished) return;
        finished = true;
        tracking.close();
        main.removeCallbacksAndMessages(null);
        if (surface.getViewTreeObserver().isAlive()) surface.getViewTreeObserver().removeOnPreDrawListener(layout);
        surface.removeAllViews();
        if (surface.getParent() instanceof ViewGroup parent) parent.removeView(surface);
        release(ad); ad = null;
        activity.getWindow().getAttributes().layoutInDisplayCutoutMode = previousCutoutMode;
        activity.getWindow().setAttributes(activity.getWindow().getAttributes());
        activity.getWindow().setFlags(previousWindowFlags & WindowManager.LayoutParams.FLAG_FULLSCREEN,
                WindowManager.LayoutParams.FLAG_FULLSCREEN);
        activity.getWindow().getDecorView().setSystemUiVisibility(previousUiFlags);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = activity.getWindow().getDecorView().getWindowInsetsController();
            if (controller != null) controller.show(WindowInsets.Type.systemBars());
        }
    }
}
