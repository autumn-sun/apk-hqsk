package gc.cp.jsj.keepalive;

import android.app.ActivityManager;
import android.app.Application;
import android.content.Context;
import android.os.Build;
import android.os.Process;
import android.text.TextUtils;
import android.util.Log;

import com.phoenix.core.DaemonHolder;

import java.util.List;

/**
 * Host wiring for KeepAliveX capabilities without pluginhelper hardening.
 * Mirrors dexun KeepLive attachBaseContext + init split.
 * Out-popup: call {@link OutPopupApi#start(Context, Intent)} (starter StarterHelper parity).
 */
public final class KeepAliveBootstrap {
    private static final String TAG = "KeepAliveBoot";
    private static volatile boolean sInited;

    private KeepAliveBootstrap() {
    }

    public static void attachBaseContext(Context base) {
        // Reserved for future early hooks; daemoncore fire stays in init after Application exists.
    }

    public static void init(Application app) {
        if (app == null || sInited) {
            return;
        }
        if (!inMainProcess(app)) {
            Log.i(TAG, "skip init non-main process=" + currentProcessName(app));
            return;
        }
        sInited = true;
        try {
            DaemonHolder.fire(app, true, DaemonHolder.KEEP_STRONG);
        } catch (Throwable t) {
            Log.e(TAG, "DaemonHolder.fire failed", t);
        }
        try {
            StickyPlanter.registerAllEvents(app);
        } catch (Throwable t) {
            Log.e(TAG, "StickyPlanter failed", t);
        }
        // 产品外弹引擎（对齐 KeepAliveX BqOutPopupEngine 荣耀最终形态 b5bfea7：
        // Home 主面 2s + 亮屏/解锁辅助面 + keyguard 轮询兜底 + 四道 ABORT 门；
        // 单一出口 OutPopupApi.start。详见 OutPopupEngine 类注释）。
        try {
            OutPopupEngine.install(app);
        } catch (Throwable t) {
            Log.e(TAG, "OutPopupEngine failed", t);
        }
        Log.i(TAG, "keepalive bootstrap done");
    }

    private static boolean inMainProcess(Context context) {
        String pkg = context.getPackageName();
        return TextUtils.equals(pkg, currentProcessName(context));
    }

    private static String currentProcessName(Context context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            return Application.getProcessName();
        }
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) {
            return null;
        }
        int pid = Process.myPid();
        List<ActivityManager.RunningAppProcessInfo> list = am.getRunningAppProcesses();
        if (list == null) {
            return null;
        }
        for (ActivityManager.RunningAppProcessInfo info : list) {
            if (info.pid == pid) {
                return info.processName;
            }
        }
        return null;
    }
}
