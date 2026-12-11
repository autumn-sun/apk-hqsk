package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.ad.MediationAdSlot;
import com.bytedance.sdk.openadsdk.mediation.manager.*;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.core.DemoAdRequest;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.ads.gromore.GromoreAdMetadata;
import gc.cp.jsj.ads.core.AdMetadata;
import java.util.List;

/** Vendor cleanup also owns late callbacks, which must never revive a closed attempt. */
abstract class BaseDemoRequest implements DemoAdRequest {
    final Activity activity;
    final FrameLayout container;
    final DemoAdFormat format;
    final String scene;
    final String codeId;
    Callback callback;
    volatile boolean disposed;
    BaseDemoRequest(Activity activity, FrameLayout container, DemoAdFormat format) {
        this(activity, container, format, format.scene);
    }
    BaseDemoRequest(Activity activity, FrameLayout container, DemoAdFormat format, String scene) {
        this.activity = activity; this.container = container; this.format = format;
        this.scene = scene; codeId = format.codeId(activity, scene);
    }
    TTAdNative loader() {
        TTAdNative value = TTAdSdk.getAdManager().createAdNative(activity);
        if (value == null) throw new IllegalStateException("SDK 未提供广告加载器");
        return value;
    }
    AdSlot slot() {
        if (codeId.isEmpty()) throw new IllegalStateException("config.adConfig 未启用或未配置 " + scene);
        int width = Math.max(1, container.getWidth()), height = Math.max(1, container.getHeight());
        float density = activity.getResources().getDisplayMetrics().density;
        return new AdSlot.Builder().setCodeId(codeId).setAdCount(1)
                .setOrientation(TTAdConstant.ORIENTATION_VERTICAL)
                .setImageAcceptedSize(width, format == DemoAdFormat.FEED ? Math.round(340 * density) : height)
                .setExpressViewAcceptedSize(width / density, format == DemoAdFormat.FEED ? 0 : height / density)
                .setMediationAdSlot(new MediationAdSlot.Builder()
                        .setExtraObject("show_adn_load_error_detail", true).build()).build();
    }
    boolean alive() { return !disposed && !activity.isFinishing() && !activity.isDestroyed(); }
    void onUi(Runnable action) { onUi(action, () -> {}); }
    void onUi(Runnable action, Runnable otherwise) { activity.runOnUiThread(() -> { if (alive()) {
        try { action.run(); } catch (RuntimeException | LinkageError error) { fail("SDK 回调", -10002, error.toString()); }
    } else {
        try { otherwise.run(); } catch (RuntimeException | LinkageError error) {
            AppLog.w(AppLog.Category.ADS_DEMO, "demo.cleanup", error.toString());
        }
    } }); }
    abstract MediationBaseManager manager();
    @Override public AdMetadata metadata(boolean showing) { return GromoreAdMetadata.read(this::manager, showing); }
    void fail(String stage, int code, String reason) {
        reportFailure(stage, code, reason, false);
    }
    void failLoad(int code, String reason) {
        reportFailure("加载", code, reason, true);
    }
    private void reportFailure(String stage, int code, String reason, boolean loading) {
        if (!alive()) return;
        StringBuilder detail = new StringBuilder(reason == null || reason.isBlank() ? "SDK 未提供具体原因" : reason);
        try {
            MediationBaseManager manager = manager();
            List<MediationAdLoadInfo> infos = manager == null ? null : manager.getAdLoadInfo();
            if (infos != null) for (MediationAdLoadInfo info : infos) {
                detail.append("\n广告源=").append(info.getAdnName()).append(" 代码位=").append(info.getMediationRit())
                        .append(" 错误码=").append(info.getErrCode()).append(" 原因=").append(info.getErrMsg());
            }
        } catch (RuntimeException | LinkageError ignored) { /* Preserve the original SDK error even if detail retrieval fails. */ }
        if (loading) callback.loadFailed(stage, code, detail.toString());
        else callback.fail(stage, code, detail.toString());
    }
    static void destroy(MediationBaseManager manager) {
        try {
            if (manager instanceof MediationSplashManager value) value.destroy();
            else if (manager instanceof MediationFullScreenManager value) value.destroy();
            else if (manager instanceof MediationRewardManager value) value.destroy();
        } catch (RuntimeException | LinkageError error) {
            AppLog.w(AppLog.Category.ADS_DEMO, "demo.cleanup", error.toString());
        }
    }
    static void detach(android.view.View view) {
        if (view != null && view.getParent() instanceof android.view.ViewGroup parent) parent.removeView(view);
    }
}
