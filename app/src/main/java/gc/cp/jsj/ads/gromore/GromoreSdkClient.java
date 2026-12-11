package gc.cp.jsj.ads.gromore;

import android.content.Context;
import com.bytedance.sdk.openadsdk.TTAdConfig;
import com.bytedance.sdk.openadsdk.TTAdSdk;
import com.bytedance.sdk.openadsdk.mediation.init.MediationConfig;
import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.R;
import gc.cp.jsj.ads.core.AdSdkClient;
import gc.cp.jsj.ads.config.AdSdkConfig;
import gc.cp.jsj.ads.privacy.GromorePrivacyController;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.logging.OperationTimer;

/** Official fusion SDK entry; ADN initialization is delegated to the official adapters. */
public final class GromoreSdkClient implements AdSdkClient {
    private final Context context;
    private final DeviceSession device;

    public GromoreSdkClient(Context context, DeviceSession device) {
        this.context = context.getApplicationContext(); this.device = device;
    }

    @Override public void start(Callback callback) {
        OperationTimer invocation = OperationTimer.start(AppLog.Category.ADS_INIT, "sdk.invoke");
        AppLog.d(AppLog.Category.ADS_INIT, "sdk.init",
                "appId=" + AdSdkConfig.APP_ID + " mediation=true sdk=" + TTAdSdk.SDK_VERSION_NAME
                        + " preview=" + BuildConfig.GROMORE_PREVIEW_ENABLED);
        TTAdConfig config = new TTAdConfig.Builder()
                .appId(AdSdkConfig.APP_ID)
                .appName(context.getString(R.string.app_name))
                .useMediation(true)
                .debug(BuildConfig.DEBUG)
                .supportMultiProcess(AdSdkConfig.MULTI_PROCESS)
                .allowShowNotify(AdSdkConfig.ALLOW_DOWNLOAD_NOTIFICATIONS)
                .customController(new GromorePrivacyController(device))
                .setMediationConfig(new MediationConfig.Builder().setHttps(true)
                        .setOpenAdnTest(BuildConfig.DEBUG && BuildConfig.GROMORE_PREVIEW_ENABLED).build())
                .build();
        invocation.mark("config.built");
        boolean configured = TTAdSdk.init(context, config);
        invocation.mark("init.return");
        if (!configured) { callback.fail(-2, "TTAdSdk.init returned false"); return; }
        AppLog.d(AppLog.Category.ADS_INIT, "sdk.start", "appId=" + AdSdkConfig.APP_ID);
        long requestedAt = OperationTimer.now();
        TTAdSdk.start(new TTAdSdk.Callback() {
            @Override public void success() {
                logCallback(requestedAt, "success");
                if (TTAdSdk.isSdkReady()) callback.success();
                else callback.fail(-3, "SDK success callback received but isSdkReady=false");
            }
            @Override public void fail(int code, String message) {
                logCallback(requestedAt, "fail code=" + code); callback.fail(code, message);
            }
        });
        invocation.mark("start.return");
    }

    private static void logCallback(long requestedAt, String result) {
        AppLog.d(AppLog.Category.ADS_INIT, "sdk.start.callback", result
                + " elapsedMs=" + ((OperationTimer.now() - requestedAt) / 1_000_000d)
                + " thread=" + Thread.currentThread().getName());
    }
}
