package gc.cp.jsj.ads.config;

import gc.cp.jsj.BuildConfig;

/** App identity and launch policy, separate from SDK implementation and business appId. */
public final class AdSdkConfig {
    public static final String APP_ID = BuildConfig.GROMORE_APP_ID;
    public static final boolean ENABLED = !APP_ID.isEmpty();
    public static final long WAIT_AFTER_RISK_MILLIS = 5000;
    public static final boolean MULTI_PROCESS = false;
    public static final boolean ALLOW_DOWNLOAD_NOTIFICATIONS = true;

    private AdSdkConfig() {}
}
