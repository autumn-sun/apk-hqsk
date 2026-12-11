package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.manager.MediationBaseManager;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;

public final class SplashDemoRequest extends BaseDemoRequest {
    private CSJSplashAd ad;
    public SplashDemoRequest(Activity activity, FrameLayout container) { this(activity, container, DemoAdFormat.SPLASH.scene); }
    public SplashDemoRequest(Activity activity, FrameLayout container, String scene) { super(activity, container, DemoAdFormat.SPLASH, scene); }
    @Override public void load(Callback value) {
        callback = value;
        callback.note("开屏全屏容器尺寸：" + container.getWidth() + "×" + container.getHeight() + "px");
        loader().loadSplashAd(slot(), new TTAdNative.CSJSplashAdListener() {
            private void accept(CSJSplashAd value, boolean rendered) {
                onUi(() -> { ad = value; if (ad == null) {
                    if (rendered) { callback.rendering(); fail("渲染", -10004, "SDK 返回空开屏广告"); }
                    else failLoad(-10004, "SDK 返回空开屏广告");
                    return;
                }
                    callback.loaded(); callback.rendering(); if (rendered) callback.ready(); },
                        () -> { if (value != null) destroy(value.getMediationManager()); });
            }
            @Override public void onSplashLoadSuccess(CSJSplashAd value) { accept(value, false); }
            @Override public void onSplashRenderSuccess(CSJSplashAd value) { accept(value, true); }
            @Override public void onSplashLoadFail(CSJAdError error) { onUi(() -> failLoad(error.getCode(), error.getMsg())); }
            @Override public void onSplashRenderFail(CSJSplashAd value, CSJAdError error) {
                onUi(() -> { ad = value; callback.rendering(); fail("渲染", error.getCode(), error.getMsg()); },
                        () -> { if (value != null) destroy(value.getMediationManager()); });
            }
        }, 5000);
    }
    @Override public void show() {
        ad.setSplashAdListener(new CSJSplashAd.SplashAdListener() {
            @Override public void onSplashAdShow(CSJSplashAd value) { onUi(callback::shown); }
            @Override public void onSplashAdClick(CSJSplashAd value) { onUi(callback::clicked); }
            @Override public void onSplashAdClose(CSJSplashAd value, int type) { onUi(callback::closed); }
        });
        View view = ad.getSplashView();
        if (view == null) { fail("展示", -10004, "SDK 返回空开屏视图"); return; }
        detach(view); container.removeAllViews(); container.addView(view, new FrameLayout.LayoutParams(-1, -1));
    }
    @Override MediationBaseManager manager() { return ad == null ? null : ad.getMediationManager(); }
    @Override public void close() { if (disposed) return; disposed = true; container.removeAllViews(); destroy(manager()); ad = null; }
}
