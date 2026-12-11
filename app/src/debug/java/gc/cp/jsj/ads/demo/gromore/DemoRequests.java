package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.widget.FrameLayout;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.core.DemoAdRequest;

public final class DemoRequests {
    private DemoRequests() {}
    public static DemoAdRequest create(DemoAdFormat format, Activity activity, FrameLayout container) {
        return create(format, format.scene, activity, container);
    }
    public static DemoAdRequest create(DemoAdFormat format, String scene, Activity activity, FrameLayout container) {
        return switch (format) {
            case SPLASH -> new SplashDemoRequest(activity, container, scene);
            case INTERSTITIAL -> new InterstitialDemoRequest(activity, container, scene);
            case REWARD -> new RewardDemoRequest(activity, container, scene);
            case FEED -> new FeedDemoRequest(activity, container, scene);
        };
    }
}
