package gc.cp.jsj;

import android.app.Application;
import gc.cp.jsj.network.LogcatApiDiagnostics;
import gc.cp.jsj.oaid.HonorOaidClient;

public final class JsjApplication extends Application {
    private AppServices services;

    @Override
    public void onCreate() {
        super.onCreate();
        services = new AppServices(this);
        // Wait asynchronously for OAID, then fetch configuration once per process.
        services.startupConfig.start();
        // This branch deliberately reads OAID before the consent screen.
        new HonorOaidClient().fetch(this, result -> {
            if (BuildConfig.DEBUG) LogcatApiDiagnostics.logOaidResult(result);
            services.device.complete(result);
        });
    }

    public AppServices services() { return services; }
}
