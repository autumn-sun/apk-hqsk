package gc.cp.jsj.ads.demo.gromore;

import android.app.Activity;
import android.widget.FrameLayout;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.core.DemoAdRequest;

public final class DemoRequests {
    private DemoRequests() {}
    public static DemoAdRequest create(DemoAdFormat format, Activity activity, FrameLayout container) {
        return switch (format) {
            case SPLASH -> new SplashDemoRequest(activity, container);
            case INTERSTITIAL -> new InterstitialDemoRequest(activity, container);
            case REWARD -> new RewardDemoRequest(activity, container);
            case FEED -> new FeedDemoRequest(activity, container);
        };
    }
}
