package gc.cp.jsj.ads.gromore;

import android.app.Activity;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.ad.MediationAdSlot;
import com.bytedance.sdk.openadsdk.mediation.manager.*;
import gc.cp.jsj.ads.core.AdMetadata;
import gc.cp.jsj.ads.core.AdRequest;
import gc.cp.jsj.logging.AppLog;
import java.util.*;

/** Shared vendor boundary for production full-screen ads and the temporary Debug controls. */
public abstract class GromoreFullScreenRequest implements AdRequest {
    final Activity activity;
    private final AdSlot slot;
    Callback callback;
    volatile boolean disposed;
    private final Set<MediationBaseManager> released = Collections.newSetFromMap(new IdentityHashMap<>());

    GromoreFullScreenRequest(Activity activity, AdSlot slot) { this.activity = activity; this.slot = slot; }
    public static AdRequest create(Activity activity, String type, String codeId) {
        var metrics = activity.getResources().getDisplayMetrics();
        var decor = activity.getWindow().getDecorView();
        int width = decor.getWidth() > 0 ? decor.getWidth() : metrics.widthPixels;
        int height = decor.getHeight() > 0 ? decor.getHeight() : metrics.heightPixels;
        AdSlot slot = new AdSlot.Builder().setCodeId(codeId).setAdCount(1)
                .setOrientation(TTAdConstant.ORIENTATION_VERTICAL).setImageAcceptedSize(width, height)
                .setExpressViewAcceptedSize(width / metrics.density, height / metrics.density)
                .setMediationAdSlot(new MediationAdSlot.Builder()
                        .setExtraObject("show_adn_load_error_detail", true).build()).build();
        return switch (type) {
            case "interstitial" -> new GromoreInterstitialRequest(activity, slot);
            case "reward" -> new GromoreRewardRequest(activity, slot);
            default -> throw new IllegalArgumentException("Unsupported full-screen type: " + type);
        };
    }
    TTAdNative loader() {
        TTAdNative value = TTAdSdk.getAdManager().createAdNative(activity);
        if (value == null) throw new IllegalStateException("SDK 未提供广告加载器");
        return value;
    }
    AdSlot slot() { return slot; }
    boolean alive() { return !disposed && !activity.isFinishing() && !activity.isDestroyed(); }
    void onUi(Runnable action) { onUi(action, () -> {}); }
    void onUi(Runnable action, Runnable otherwise) {
        activity.runOnUiThread(() -> {
            if (alive()) {
                try { action.run(); }
                catch (RuntimeException | LinkageError error) { fail("SDK 回调", -10002, error.toString()); }
            } else {
                try { otherwise.run(); }
                catch (RuntimeException | LinkageError error) { logCleanup(error); }
            }
        });
    }
    public abstract MediationBaseManager manager();
    @Override public AdMetadata metadata(boolean showing) { return GromoreAdMetadata.read(this::manager, showing); }
    void fail(String stage, int code, String message) { reportFailure(stage, code, message, false); }
    void failLoad(int code, String message) { reportFailure("加载", code, message, true); }
    private void reportFailure(String stage, int code, String message, boolean loading) {
        if (!alive()) return;
        StringBuilder detail = new StringBuilder(message == null || message.isBlank() ? "SDK 未提供具体原因" : message);
        try {
            var manager = manager();
            var infos = manager == null ? null : manager.getAdLoadInfo();
            if (infos != null) for (var info : infos) detail.append("\n广告源=").append(info.getAdnName())
                    .append(" 代码位=").append(info.getMediationRit()).append(" 错误码=").append(info.getErrCode())
                    .append(" 原因=").append(info.getErrMsg());
        } catch (RuntimeException | LinkageError ignored) { /* Retain the SDK's original error. */ }
        if (loading) callback.loadFailed(stage, code, detail.toString());
        else callback.fail(stage, code, detail.toString());
    }
    void destroy(MediationBaseManager manager) {
        if (manager == null || !released.add(manager)) return;
        try {
            if (manager instanceof MediationFullScreenManager value) value.destroy();
            else if (manager instanceof MediationRewardManager value) value.destroy();
        } catch (RuntimeException | LinkageError error) { logCleanup(error); }
    }
    private static void logCleanup(Throwable error) {
        AppLog.w(AppLog.Category.ADS_TABS, "tabAd.cleanup", error.toString());
    }
}
