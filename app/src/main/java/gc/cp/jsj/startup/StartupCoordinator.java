package gc.cp.jsj.startup;

import android.content.Context;

import java.util.Map;
import java.util.concurrent.CompletableFuture;

import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.network.LogcatApiDiagnostics;
import gc.cp.jsj.oaid.HonorOaidClient;
import gc.cp.jsj.risk.RiskController;
import gc.cp.jsj.risk.RiskDecision;

/** Entry consent gate -> one process OAID -> configuration/tracking/risk for each distinct entry. */
public final class StartupCoordinator {
    private final Context appContext;
    private final DeviceSession device;
    private final RiskController risk;
    private boolean started;

    public StartupCoordinator(Context context, DeviceSession device, RiskController risk) {
        this.appContext = context.getApplicationContext();
        this.device = device;
        this.risk = risk;
    }

    public synchronized CompletableFuture<RiskDecision> start(Map<String, String> entry, String sourcePackage) {
        CompletableFuture<RiskDecision> request = risk.start(entry, sourcePackage);
        if (!started) {
            started = true;
            new HonorOaidClient().fetch(appContext, result -> {
                if (BuildConfig.DEBUG) LogcatApiDiagnostics.logOaidResult(result);
                device.complete(result);
            });
        }
        return request;
    }
}
