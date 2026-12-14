package gc.cp.jsj;

import android.content.Context;
import android.os.Build;

import java.util.concurrent.Executors;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.api.EventTrackingApi;
import gc.cp.jsj.ads.core.AdSdkStartup;
import gc.cp.jsj.ads.gromore.GromoreSdkClient;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.attribution.AttributionRepository;
import gc.cp.jsj.attribution.SharedPreferencesAttributionStore;
import gc.cp.jsj.cache.AdnConfigRepository;
import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.crypto.AesCodec;
import gc.cp.jsj.crypto.GzipCustomCodec;
import gc.cp.jsj.crypto.ProtocolSecrets;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.network.ApiClient;
import gc.cp.jsj.network.ApiDiagnostics;
import gc.cp.jsj.network.LogcatApiDiagnostics;
import gc.cp.jsj.network.RequestHeaders;
import gc.cp.jsj.network.UrlConnectionTransport;
import gc.cp.jsj.startup.StartupConfigLoader;
import gc.cp.jsj.startup.StartupCoordinator;
import gc.cp.jsj.risk.AndroidRiskChecks;
import gc.cp.jsj.risk.LogcatRiskDiagnostics;
import gc.cp.jsj.risk.RiskController;
import gc.cp.jsj.risk.RiskDiagnostics;
import gc.cp.jsj.risk.RiskEngine;
import gc.cp.jsj.risk.RiskPolicy;
import gc.cp.jsj.tracking.AndroidTrackingIdentity;
import gc.cp.jsj.tracking.EventTracker;

/** Composition root: feature classes depend on their own interfaces, not on MainActivity. */
public final class AppServices {
    public final ApiEnvironment environment = ApiEnvironment.fromBuildValue(BuildConfig.API_ENVIRONMENT);
    public final DeviceSession device = new DeviceSession(Build.BRAND, Build.MODEL);
    public final AggApi aggApi;
    public final EventTrackingApi eventTrackingApi;
    public final AdnConfigRepository adnConfigRepository;
    public final StartupConfigLoader startupConfig;
    public final StartupCoordinator startup;
    public final EventTracker tracker;
    public final gc.cp.jsj.ads.tracking.AdTracker adTracker;
    public final RiskController risk;
    public final AttributionRepository attribution;
    public final AdSdkStartup adSdk;
    public final gc.cp.jsj.ads.config.AdConfigStore adConfig = new gc.cp.jsj.ads.config.AdConfigStore();

    AppServices(Context context) {
        adSdk = new AdSdkStartup(new GromoreSdkClient(context, device), state -> {
            String detail = "status=" + state.status() + " code=" + state.errorCode() + " message=" + state.message();
            if (state.status() == gc.cp.jsj.ads.core.AdSdkState.Status.FAILED) {
                AppLog.e(AppLog.Category.ADS_INIT, "sdk.state", detail);
            } else AppLog.d(AppLog.Category.ADS_INIT, "sdk.state", detail);
        }, gc.cp.jsj.ads.config.AdSdkConfig.ENABLED);
        ApiClient client = new ApiClient(environment, device,
                new RequestHeaders(BuildConfig.BUSINESS_APP_ID, BuildConfig.VERSION_NAME,
                        ProtocolSecrets.authorizationSuffix(), device),
                new UrlConnectionTransport(), new AesCodec(ProtocolSecrets.aesKey()),
                new GzipCustomCodec(ProtocolSecrets.alphabet()), Executors.newFixedThreadPool(3),
                BuildConfig.DEBUG ? new LogcatApiDiagnostics() : ApiDiagnostics.NONE);
        aggApi = new AggApi(client);
        eventTrackingApi = new EventTrackingApi(client);
        startupConfig = new StartupConfigLoader(device, aggApi, BuildConfig.BUSINESS_APP_ID, adConfig);
        tracker = new EventTracker(device, eventTrackingApi, AndroidTrackingIdentity.create(device));
        adTracker = new gc.cp.jsj.ads.tracking.AdTracker(tracker);
        attribution = new AttributionRepository(new SharedPreferencesAttributionStore(
                context.getSharedPreferences("attribution_cache", Context.MODE_PRIVATE),
                environment, BuildConfig.BUSINESS_APP_ID));
        risk = new RiskController(startupConfig, tracker,
                new RiskEngine(new AndroidRiskChecks(context), RiskPolicy.defaults()),
                attribution,
                Executors.newSingleThreadExecutor(), BuildConfig.DEBUG ? new LogcatRiskDiagnostics() : RiskDiagnostics.NONE);
        startup = new StartupCoordinator(context, device, risk);
        adnConfigRepository = new AdnConfigRepository(context.getSharedPreferences("api_cache", Context.MODE_PRIVATE),
                aggApi, environment, BuildConfig.BUSINESS_APP_ID, device.brand);
    }

    public static AppServices from(Context context) {
        return ((JsjApplication) context.getApplicationContext()).services();
    }
}
