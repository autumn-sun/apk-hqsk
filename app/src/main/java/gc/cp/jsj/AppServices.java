package gc.cp.jsj;

import android.content.Context;
import android.os.Build;

import java.util.concurrent.Executors;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.api.EventTrackingApi;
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

/** Composition root: feature classes depend on their own interfaces, not on MainActivity. */
public final class AppServices {
    public final ApiEnvironment environment = ApiEnvironment.fromBuildValue(BuildConfig.API_ENVIRONMENT);
    public final DeviceSession device = new DeviceSession(Build.BRAND, Build.MODEL);
    public final AggApi aggApi;
    public final EventTrackingApi eventTrackingApi;
    public final AdnConfigRepository adnConfigRepository;
    public final StartupConfigLoader startupConfig;

    AppServices(Context context) {
        ApiClient client = new ApiClient(environment, device,
                new RequestHeaders(BuildConfig.BUSINESS_APP_ID, BuildConfig.VERSION_NAME,
                        ProtocolSecrets.authorizationSuffix(), device),
                new UrlConnectionTransport(), new AesCodec(ProtocolSecrets.aesKey()),
                new GzipCustomCodec(ProtocolSecrets.alphabet()), Executors.newFixedThreadPool(3),
                BuildConfig.DEBUG ? new LogcatApiDiagnostics() : ApiDiagnostics.NONE);
        aggApi = new AggApi(client);
        eventTrackingApi = new EventTrackingApi(client);
        startupConfig = new StartupConfigLoader(device, aggApi, BuildConfig.BUSINESS_APP_ID);
        adnConfigRepository = new AdnConfigRepository(context.getSharedPreferences("api_cache", Context.MODE_PRIVATE),
                aggApi, environment, BuildConfig.BUSINESS_APP_ID, device.brand);
    }

    public static AppServices from(Context context) {
        return ((JsjApplication) context.getApplicationContext()).services();
    }
}
