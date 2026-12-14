package gc.cp.jsj;

import android.app.Application;
import android.content.Context;

import gc.cp.jsj.keepalive.KeepAliveBootstrap;

public final class JsjApplication extends Application {
    private AppServices services;

    @Override
    protected void attachBaseContext(Context base) {
        super.attachBaseContext(base);
        KeepAliveBootstrap.attachBaseContext(base);
    }

    @Override
    public void onCreate() {
        gc.cp.jsj.logging.OperationTimer timer = gc.cp.jsj.logging.OperationTimer.start(gc.cp.jsj.logging.AppLog.Category.LAUNCH, "application.create");
        super.onCreate();
        KeepAliveBootstrap.init(this);
        services = new AppServices(this);
        timer.mark("services.ready");
    }

    public AppServices services() { return services; }
}
