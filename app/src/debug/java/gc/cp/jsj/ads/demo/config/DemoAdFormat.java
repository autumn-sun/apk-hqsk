package gc.cp.jsj.ads.demo.config;

import android.content.Context;
import gc.cp.jsj.AppServices;

/** Temporary controls read the same remotely configured placements as production callers. */
public enum DemoAdFormat {
    SPLASH("开屏", "launchSplash", "splash"),
    INTERSTITIAL("插屏", "tabSwitch", "interstitial"),
    REWARD("激励视频", "tabSwitch", "reward"),
    FEED("信息流", "tabSwitch", "feed");

    public final String label, scene, type;
    DemoAdFormat(String label, String scene, String type) {
        this.label = label; this.scene = scene; this.type = type;
    }
    public String codeId(Context context) {
        return codeId(context, scene);
    }
    public String codeId(Context context, String scene) {
        var placement = AppServices.from(context).adConfig.current().placement(scene, type);
        return placement == null ? "" : placement.codeId;
    }
    public static DemoAdFormat fromType(String scene, String type) {
        // Preserve the pre-existing optional type for the standard launch splash only.
        if (type.isEmpty() && "launchSplash".equals(scene)) return SPLASH;
        for (var format : values()) if (format.type.equals(type)) return format;
        return null;
    }
}
