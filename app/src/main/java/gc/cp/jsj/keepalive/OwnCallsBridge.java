package gc.cp.jsj.keepalive;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;

/** Main-dex launch bridge for call ACTIVE / timeout (no starter ClassLoader). */
public final class OwnCallsBridge {
    private static final String TAG = "Bridge";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    public static final long COOLDOWN_MS = 12_000L;
    private static final long ARM_STALE_MS = 8_000L;

    private static volatile Runnable sLaunch;
    private static final AtomicBoolean sLaunched = new AtomicBoolean(false);
    private static final AtomicBoolean sInFlight = new AtomicBoolean(false);
    private static volatile long sCooldownUntilElapsed;
    private static volatile long sArmedAtElapsed;

    private OwnCallsBridge() {
    }

    public static boolean isInFlight() {
        long now = SystemClock.elapsedRealtime();
        if (now < sCooldownUntilElapsed) {
            return true;
        }
        if (!sInFlight.get()) {
            return false;
        }
        if (now - sArmedAtElapsed > ARM_STALE_MS) {
            sInFlight.set(false);
            return false;
        }
        return true;
    }

    public static void armLaunch(Runnable launch) {
        if (launch == null) {
            return;
        }
        sLaunch = launch;
        sLaunched.set(false);
        sArmedAtElapsed = SystemClock.elapsedRealtime();
        sInFlight.set(true);
        Log.i(TAG, "armLaunch");
    }

    public static boolean fireLaunchOnce() {
        if (!sLaunched.compareAndSet(false, true)) {
            return false;
        }
        Runnable r = sLaunch;
        sLaunch = null;
        if (r == null) {
            sInFlight.set(false);
            Log.i(TAG, "fireLaunchOnce empty");
            return false;
        }
        Log.i(TAG, "fireLaunchOnce");
        MAIN.post(() -> {
            try {
                r.run();
            } catch (Throwable t) {
                Log.e(TAG, "fireLaunch error", t);
            } finally {
                sCooldownUntilElapsed = SystemClock.elapsedRealtime() + COOLDOWN_MS;
                sInFlight.set(false);
            }
        });
        return true;
    }

    public static void notifyCallActive(Context context) {
        boolean fired = fireLaunchOnce();
        Log.i(TAG, "notifyCallActive fired=" + fired);
        if (!fired) {
            OwnCallsBal.onCallActive(context);
        }
    }
}
