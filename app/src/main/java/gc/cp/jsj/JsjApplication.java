package gc.cp.jsj;

import android.app.Application;

public final class JsjApplication extends Application {
    private AppServices services;

    @Override
    public void onCreate() {
        gc.cp.jsj.logging.OperationTimer timer = gc.cp.jsj.logging.OperationTimer.start(gc.cp.jsj.logging.AppLog.Category.LAUNCH, "application.create");
        super.onCreate();
        services = new AppServices(this);
        timer.mark("services.ready");
    }

    public AppServices services() { return services; }
}
