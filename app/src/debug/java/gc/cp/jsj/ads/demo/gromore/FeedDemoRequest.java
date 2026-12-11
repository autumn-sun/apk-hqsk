package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.view.View;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.ad.MediationExpressRenderListener;
import com.bytedance.sdk.openadsdk.mediation.manager.MediationBaseManager;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.ui.*;
import java.util.List;

public final class FeedDemoRequest extends BaseDemoRequest {
    private TTFeedAd ad;
    private DemoImageLoader images;
    private boolean express;
    public FeedDemoRequest(Activity activity, FrameLayout container) { this(activity, container, DemoAdFormat.FEED.scene); }
    public FeedDemoRequest(Activity activity, FrameLayout container, String scene) { super(activity, container, DemoAdFormat.FEED, scene); }
    @Override public void load(Callback value) {
        callback = value;
        loader().loadFeedAd(slot(), new TTAdNative.FeedAdListener() {
            @Override public void onError(int code, String message) { onUi(() -> failLoad(code, message)); }
            @Override public void onFeedAdLoad(List<TTFeedAd> ads) {
                onUi(() -> {
                    if (ads == null || ads.isEmpty() || ads.get(0) == null) { failLoad(-10004, "SDK 返回空信息流列表"); return; }
                    ad = ads.get(0);
                    for (int i = 1; i < ads.size(); i++) if (ads.get(i) != null && ads.get(i) != ad) ads.get(i).destroy();
                    callback.loaded();
                    ad.setDislikeCallback(activity, new TTAdDislike.DislikeInteractionCallback() {
                        @Override public void onShow() { onUi(() -> callback.note("不感兴趣面板打开")); }
                        @Override public void onSelected(int position, String reason, boolean enforce) { onUi(callback::closed); }
                        @Override public void onCancel() { onUi(() -> callback.note("不感兴趣面板关闭")); }
                    });
                    express = ad.getMediationManager() != null && ad.getMediationManager().isExpress();
                    if (!express) { callback.ready(); return; }
                    ad.setExpressRenderListener(new MediationExpressRenderListener() {
                        @Override public void onRenderFail(View view, String message, int code) { onUi(() -> fail("渲染", code, message)); }
                        @Override public void onRenderSuccess(View view, float width, float height, boolean ready) { onUi(callback::ready); }
                        @Override public void onAdClick() { onUi(callback::clicked); }
                        @Override public void onAdShow() { onUi(callback::shown); }
                    });
                    callback.rendering(); ad.render();
                }, () -> { if (ads != null) for (TTFeedAd value : ads) if (value != null) value.destroy(); });
            }
        });
    }
    @Override public void show() {
        View view;
        if (express) view = ad.getAdView();
        else {
            images = new DemoImageLoader();
            view = new NativeFeedRenderer(activity, images).build(ad, new TTNativeAd.AdInteractionListener() {
                @Override public void onAdClicked(View view, TTNativeAd value) { onUi(callback::clicked); }
                @Override public void onAdCreativeClick(View view, TTNativeAd value) { onUi(callback::clicked); }
                @Override public void onAdShow(TTNativeAd value) { onUi(callback::shown); }
            }, error -> fail("素材", -10007, error));
        }
        if (view == null) { fail("展示", -10004, "SDK 返回空信息流视图"); return; }
        detach(view); container.removeAllViews(); container.addView(view, new FrameLayout.LayoutParams(-1, -2));
    }
    @Override public void resume() { if (ad != null && ad.getMediationManager() != null) ad.getMediationManager().onResume(); }
    @Override public void pause() { if (ad != null && ad.getMediationManager() != null) ad.getMediationManager().onPause(); }
    @Override MediationBaseManager manager() { return ad == null ? null : ad.getMediationManager(); }
    @Override public void close() {
        if (disposed) return; disposed = true;
        if (images != null) images.close(); container.removeAllViews();
        try { if (ad != null) ad.destroy(); } finally { ad = null; }
    }
}
