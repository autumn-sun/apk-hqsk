package gc.cp.jsj.oaid;

import android.content.Context;
import android.content.ContextWrapper;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/** Keep manufacturer service connections independent of a busy UI thread (public API 29+). */
public final class OaidServiceContext extends ContextWrapper {
    // Process lifetime: vendor implementations may retain their application context between calls.
    // This must not be the executor on which a synchronous vendor call is waiting for its result.
    private static final Executor CALLBACKS = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "oaid-service"); thread.setDaemon(true); return thread;
    });

    public OaidServiceContext(Context context) { super(context.getApplicationContext()); }
    @Override public Context getApplicationContext() { return this; }
    @Override public boolean bindService(Intent service, ServiceConnection connection, int flags) {
        if (Build.VERSION.SDK_INT >= 29) return getBaseContext().bindService(service, flags, CALLBACKS, connection);
        return super.bindService(service, connection, flags);
    }
}
