package gc.cp.jsj.keepalive;

import android.app.Application;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import gc.cp.jsj.MainActivity;

/**
 * 测试用例，不是产品逻辑。
 * 对齐 KeepAliveX {@code BqOutPopupEngine}：
 * 灭屏取消；亮屏时如果还锁着就等解锁；没锁则亮屏后拉起；
 * {@code USER_PRESENT} 立刻拉起。出口只有 {@link OutPopupApi#start(Context, Intent)}。
 */
public final class OutPopupUnlockTestCase {
    private static final String TAG = "OutPopupUnlockTest";
    /** Same delay as KeepAliveX onScreenOn. */
    private static final long SCREEN_ON_DELAY_MS = 3_000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean sInstalled;
    private static Application sApp;
    private static final Runnable FIRE = new Runnable() {
        @Override
        public void run() {
            Application app = sApp;
            if (app == null) {
                return;
            }
            Log.i(TAG, "TEST CASE fire OutPopupApi.start");
            Intent target = new Intent(app, MainActivity.class);
            target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
            OutPopupApi.start(app, target);
        }
    };

    private OutPopupUnlockTestCase() {
    }

    public static void install(Application app) {
        if (app == null || sInstalled) {
            return;
        }
        sInstalled = true;
        sApp = app;
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_SCREEN_OFF);
        filter.addAction(Intent.ACTION_SCREEN_ON);
        filter.addAction(Intent.ACTION_USER_PRESENT);
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) {
                    return;
                }
                String action = intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    MAIN.removeCallbacks(FIRE);
                    return;
                }
                if (Intent.ACTION_USER_PRESENT.equals(action)) {
                    Log.i(TAG, "TEST CASE USER_PRESENT");
                    schedule(0L);
                    return;
                }
                if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    if (isKeyguardLocked(app)) {
                        Log.i(TAG, "TEST CASE SCREEN_ON locked, wait USER_PRESENT");
                        return;
                    }
                    Log.i(TAG, "TEST CASE SCREEN_ON unlocked");
                    schedule(SCREEN_ON_DELAY_MS);
                }
            }
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }
        Log.i(TAG, "TEST CASE installed: screen on / unlock -> out popup");
    }

    private static void schedule(long delayMs) {
        MAIN.removeCallbacks(FIRE);
        MAIN.postDelayed(FIRE, Math.max(0L, delayMs));
    }

    private static boolean isKeyguardLocked(Context context) {
        try {
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable t) {
            return false;
        }
    }
}
