package gc.cp.jsj.ads.demo.config;

import android.content.Context;
import gc.cp.jsj.AppServices;

/** Temporary controls read the same remotely configured placements as production callers. */
public enum DemoAdFormat {
    SPLASH("开屏", "launchSplash", "splash"),
    INTERSTITIAL("插屏", "homeInterstitial", "interstitial"),
    REWARD("激励视频", "rewardVideo", "reward"),
    FEED("信息流", "homeFeed", "feed");

    public final String label, scene, type;
    DemoAdFormat(String label, String scene, String type) {
        this.label = label; this.scene = scene; this.type = type;
    }
    public String codeId(Context context) {
        var placement = AppServices.from(context).adConfig.current().placement(scene, type);
        return placement == null ? "" : placement.codeId;
    }
}
