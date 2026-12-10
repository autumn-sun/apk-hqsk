package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.manager.MediationBaseManager;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import java.util.*;

/** GroMore interstitial/fullscreen slots use the unified full-screen-video API. */
public final class InterstitialDemoRequest extends BaseDemoRequest {
    private TTFullScreenVideoAd ad;
    private final Set<TTFullScreenVideoAd> owned = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean showing;
    public InterstitialDemoRequest(Activity activity, FrameLayout container) { super(activity, container, DemoAdFormat.INTERSTITIAL); }
    @Override public void load(Callback value) {
        callback = value;
        loader().loadFullScreenVideoAd(slot(), new TTAdNative.FullScreenVideoAdListener() {
            @Override public void onError(int code, String message) { onUi(() -> fail("加载", code, message)); }
            @Override public void onFullScreenVideoAdLoad(TTFullScreenVideoAd value) { accept(value, false); }
            @Override public void onFullScreenVideoCached() { onUi(() -> { if (ad != null) callback.ready(); }); }
            @Override public void onFullScreenVideoCached(TTFullScreenVideoAd value) { accept(value, true); }
        });
    }
    private void accept(TTFullScreenVideoAd value, boolean cached) {
        onUi(() -> {
            if (value == null) { fail("加载", -10004, "SDK 返回空插屏广告"); return; }
            owned.add(value); if (!showing) ad = value;
            callback.loaded();
            if (cached || (manager() != null && manager().isReady())) callback.ready();
        }, () -> { if (value != null) destroy(value.getMediationManager()); });
    }
    @Override public void show() {
        if (manager() != null && !manager().isReady()) { fail("展示", -10005, "插屏缓存不可用：isReady=false"); return; }
        showing = true;
        ad.setFullScreenVideoAdInteractionListener(new TTFullScreenVideoAd.FullScreenVideoAdInteractionListener() {
            @Override public void onAdShow() { onUi(callback::shown); }
            @Override public void onAdVideoBarClick() { onUi(callback::clicked); }
            @Override public void onAdClose() { onUi(callback::closed); }
            @Override public void onVideoComplete() { onUi(() -> callback.note("视频播放完成")); }
            @Override public void onSkippedVideo() { onUi(() -> callback.note("视频跳过回调")); }
        });
        ad.showFullScreenVideoAd(activity);
    }
    @Override MediationBaseManager manager() { return ad == null ? null : ad.getMediationManager(); }
    @Override public void close() {
        if (disposed) return; disposed = true;
        try { for (TTFullScreenVideoAd value : owned) destroy(value.getMediationManager()); }
        finally { owned.clear(); ad = null; }
    }
}
