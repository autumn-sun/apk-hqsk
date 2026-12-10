package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.os.Bundle;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.manager.MediationBaseManager;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import java.util.*;

public final class RewardDemoRequest extends BaseDemoRequest {
    private TTRewardVideoAd ad;
    private final Set<TTRewardVideoAd> owned = Collections.newSetFromMap(new IdentityHashMap<>());
    private boolean showing;
    public RewardDemoRequest(Activity activity, FrameLayout container) { super(activity, container, DemoAdFormat.REWARD); }
    @Override public void load(Callback value) {
        callback = value;
        loader().loadRewardVideoAd(slot(), new TTAdNative.RewardVideoAdListener() {
            @Override public void onError(int code, String message) { onUi(() -> fail("加载", code, message)); }
            @Override public void onRewardVideoAdLoad(TTRewardVideoAd value) { accept(value, false); }
            @Override public void onRewardVideoCached() { onUi(() -> { if (ad != null) callback.ready(); }); }
            @Override public void onRewardVideoCached(TTRewardVideoAd value) { accept(value, true); }
        });
    }
    private void accept(TTRewardVideoAd value, boolean cached) {
        onUi(() -> {
            if (value == null) { fail("加载", -10004, "SDK 返回空激励视频广告"); return; }
            owned.add(value); if (!showing) ad = value;
            callback.loaded();
            if (cached || (manager() != null && manager().isReady())) callback.ready();
        }, () -> { if (value != null) destroy(value.getMediationManager()); });
    }
    @Override public void show() {
        if (manager() != null && !manager().isReady()) { fail("展示", -10005, "激励视频缓存不可用：isReady=false"); return; }
        showing = true;
        ad.setRewardAdInteractionListener(new TTRewardVideoAd.RewardAdInteractionListener() {
            @Override public void onAdShow() { onUi(callback::shown); }
            @Override public void onAdVideoBarClick() { onUi(callback::clicked); }
            @Override public void onAdClose() { onUi(callback::closed); }
            @Override public void onVideoComplete() { onUi(() -> callback.note("视频播放完成（Demo 不发放业务奖励）")); }
            @Override public void onVideoError() { onUi(() -> fail("播放", -10006, "SDK 返回 onVideoError，未提供具体错误码和原因")); }
            @Override public void onRewardVerify(boolean valid, int amount, String name, int code, String message) {
                onUi(() -> callback.note("奖励校验 valid=" + valid + " code=" + code + " message=" + message));
            }
            @Override public void onRewardArrived(boolean valid, int type, Bundle extras) {
                onUi(() -> callback.note("奖励到达 valid=" + valid + " type=" + type + " extra=" + extras));
            }
            @Override public void onSkippedVideo() { onUi(() -> callback.note("视频跳过回调")); }
        });
        ad.showRewardVideoAd(activity);
    }
    @Override MediationBaseManager manager() { return ad == null ? null : ad.getMediationManager(); }
    @Override public void close() {
        if (disposed) return; disposed = true;
        try { for (TTRewardVideoAd value : owned) destroy(value.getMediationManager()); }
        finally { owned.clear(); ad = null; }
    }
}
