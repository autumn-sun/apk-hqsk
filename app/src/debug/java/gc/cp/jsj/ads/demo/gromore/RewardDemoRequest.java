package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.mediation.manager.MediationBaseManager;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.gromore.GromoreFullScreenRequest;
import gc.cp.jsj.ads.gromore.GromoreRewardRequest;

/** Temporary UI delegates to the same SDK implementation as the production Tab scene. */
public final class RewardDemoRequest extends BaseDemoRequest {
    private GromoreFullScreenRequest request;
    public RewardDemoRequest(Activity activity, FrameLayout container) { this(activity, container, DemoAdFormat.REWARD.scene); }
    public RewardDemoRequest(Activity activity, FrameLayout container, String scene) { super(activity, container, DemoAdFormat.REWARD, scene); }
    @Override public void load(Callback callback) {
        request = new GromoreRewardRequest(activity, slot()); request.load(callback);
    }
    @Override public void show() { request.show(); }
    @Override MediationBaseManager manager() { return request == null ? null : request.manager(); }
    @Override public void close() { if (disposed) return; disposed = true; if (request != null) request.close(); }
}
