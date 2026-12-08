package gc.cp.jsj;

import android.app.Application;

public final class JsjApplication extends Application {
    private AppServices services;

    @Override
    public void onCreate() {
        super.onCreate();
        services = new AppServices(this);
    }

    public AppServices services() { return services; }
}
