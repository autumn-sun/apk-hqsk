package com.phoenix.core;

import android.app.Activity;
import android.app.Instrumentation;
import android.app.Presentation;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.TextUtils;

import androidx.annotation.Keep;

import com.phoenix.core.client.CoreManagerServer;
import com.phoenix.core.component.DJobService;
import com.phoenix.core.component.DaemonS;
import com.phoenix.core.component.LJobService;
import com.phoenix.core.hook.HandlerCallbackHook;
import com.phoenix.core.notification.INotification;
import com.phoenix.core.utils.ProviderWakeHelper;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.core.utils.SmartPowerQuietPrefs;
import com.phoenix.core.utils.Utils;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;

import java.io.File;
import java.util.concurrent.atomic.AtomicLong;

public class DaemonHolder {

    public static INotification sNotificationCreator;
    public static Class<? extends Service> sServiceClass;
    public static Class<? extends Instrumentation> sInstrumentationClass;
    public interface RevivalCallback {
        void onDaemonServiceStart(Context context);
    }
    public interface MainRevivalCallback {
        void onMainProcessWake(Context context);
    }
    public interface NotificationFallback {
        void show(Context context);
    }
    public interface IdleHeartbeatCallback {
        void onIdleHeartbeat(Context context);
    }
    public interface ProbeInvalidateCallback {
        void invalidateProbeCache();
    }
    public interface PulseScheduleCallback {
        void schedulePulse(Context context);
    }
    public interface SyncExemptionPulseCallback {
        void onSyncExemptionPulse(Context context);
    }
    public interface ProcessDeadCallback {
        void onProcessDead(Context context, String processName);
    }
    public interface AggressiveKeepGate {
        boolean blocksMatrixFire(Context context);

        boolean blocksFgsPromotion(Context context);
    }
    public static RevivalCallback sRevivalCallback;
    public static MainRevivalCallback sMainRevivalCallback;
    public static NotificationFallback sNotificationFallback;
    public static IdleHeartbeatCallback sIdleHeartbeat;
    public static ProbeInvalidateCallback sProbeInvalidate;
    public static PulseScheduleCallback sPulseSchedule;
    public static SyncExemptionPulseCallback sSyncExemptionPulse;
    public static ProcessDeadCallback sProcessDeadCallback;
    public static AggressiveKeepGate sAggressiveKeepGate;
    public static Handler sHandler;
    public static int sLevel;
    public static final int KEEP_NORMAL = 0;
    public static final int KEEP_STRONG = 1;
    public static long sAliveTime = 0L;
    public static long sUpdateTime = 0L;
    private static final AtomicLong sLastDaemonNotifyMs = new AtomicLong(0);
    private static final long DAEMON_NOTIFY_INTERVAL_MS = 2000L;

    public static void saveLevel(Context context, int level, long updateTime) {
        if (context == null) return;
        try {
            context.getSharedPreferences(SmartPowerQuietPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                    .edit()
                    .putInt("keep_level", level)
                    .putLong("update_time", updateTime)
                    .apply();
        } catch (Throwable ignored) {}
    }

    public static void restoreLevel(Context context) {
        if (context == null) return;
        try {
            int level = context.getSharedPreferences(SmartPowerQuietPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                    .getInt("keep_level", -1);
            if (level != -1) {
                sLevel = level;
            }
            long updateTime = context.getSharedPreferences(SmartPowerQuietPrefs.PREFS_NAME, Context.MODE_PRIVATE)
                    .getLong("update_time", -1);
            if (updateTime != -1) {
                sUpdateTime = updateTime;
            }
        } catch (Throwable ignored) {}
    }

    static {
        try {
            System.loadLibrary(BuildConfig.LIB_NAME);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to loadLibrary: ", tr);
            }
        }
    }

    private DaemonHolder() {
    }

    private static void attach(Context base) {
//        HandlerCallbackHook.get().install();
//        StarterHelper.hookActivityManager(base);
//        IPackageManagerHook.initialize(base);
//        IPackageManagerHook.get().install();
    }

    /**
     * 启动保活
     *
     * @param context
     * @param enable
     */
    public static void fire(Context context, boolean enable) {
        restoreLevel(context);
        fire(context, enable, sLevel, Constants.INTERVAL_TIME);
    }

    /**
     * 启动保活
     *
     * @param context
     * @param enable
     * @param level
     */
    public static void fire(Context context, boolean enable, int level) {
        saveLevel(context, level, Constants.INTERVAL_TIME);
        fire(context, enable, level, Constants.INTERVAL_TIME);
    }

    /**
     * 启动保活
     *
     * @param context
     * @param enable     是否启用保活
     * @param level      保活等级，分为普通、增强、弱
     * @param updateTime 保活更新时间，默认为 15 秒，单位：秒
     */
    public static void fire(Context context, boolean enable, int level, long updateTime) {
        String packageName = context.getPackageName();
        String processName = Utils.getProcessName();
        if (BuildConfig.FORCE_LOG) {
            L.i(String.format("################################ fire : %s ################################", processName));
            L.d("fire(): enable = " + enable + ", level = " + level + ", updateTime = " + updateTime);
        }

        attach(context);
        AggressiveKeepGate gate = sAggressiveKeepGate;
        boolean deferAggressive = gate != null && gate.blocksMatrixFire(context);
        if (!deferAggressive) {
            VDisplay.INSTANCE.ensureShown(context);
        }

        CoreManagerServer.mContext = context;
        CoreManagerServer.INSTANCE.setEnable(enable);
        sLevel = level;
        sUpdateTime = updateTime;
        saveLevel(context, level, updateTime);
        sAliveTime = System.currentTimeMillis();

//        Utils.setComponentState(context, enable, DaemonS.S0.class);
//        Utils.setComponentState(context, enable, DaemonS.S1.class);
//        Utils.setComponentState(context, enable, DaemonS.S2.class);
//        Utils.setComponentState(context, enable, DaemonS.S3.class);
//        Utils.setComponentState(context, enable, DaemonS.S4.class);
//        Utils.setComponentState(context, enable, DaemonS.S5.class);
//        Utils.setComponentState(context, enable, DaemonS.S6.class);
//        Utils.setComponentState(context, enable, DaemonS.S7.class);
//        if (BuildConfig.USE_LINKER) {
//            Utils.setComponentState(context, enable, DaemonS.S8.class);
//        }
//        Utils.setComponentState(context, enable, DJobService.class);
//        Utils.setComponentState(context, enable, LJobService.class);

//        HandlerCallbackHook.get().install();
//        StarterHelper.hookActivityManager(context);
//        IPackageManagerHook.initialize(context);
//        IPackageManagerHook.get().install();

        if (!enable) {
            return;
        }

        try {
            if (!CoreManagerServer.INSTANCE.isInitKeepAlive) {
                if (BuildConfig.FORCE_LOG) {
                    L.d("@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@@ processName: " + processName);
                }
                if (TextUtils.equals(processName, packageName)) {
                    if (!deferAggressive) {
                        ServiceUtils.fireService(context);
                    }
                    DJobService.schedule(context, true);
                    LJobService.schedule(context, true);
                    if (sLevel == KEEP_STRONG && !deferAggressive) {
                        ProcessManager.fire(context);
//                        context.startService(new Intent(context, ScheduledService.class));
                    }
                } else if (TextUtils.equals(processName, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_SERVICE}))) {
                    CoreManagerServer.INSTANCE.mNiceName = CoreManagerServer.PROC_SERVICE;
                    CoreManagerServer.INSTANCE.mLockerName = new File(context.getFilesDir(), CoreManagerServer.ZZY_SERVICE).getPath();
                    CoreManagerServer.INSTANCE.mIntent = new Intent(context, DaemonS.S1.class);
                    new Thread(() -> CoreManagerServer.INSTANCE.holdFileLock(context)).start();
                } else if (TextUtils.equals(processName, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_DAEMON}))) {
                    CoreManagerServer.INSTANCE.mNiceName = CoreManagerServer.PROC_DAEMON;
                    CoreManagerServer.INSTANCE.mLockerName = new File(context.getFilesDir(), CoreManagerServer.ZZY_DAEMON).getPath();
                    CoreManagerServer.INSTANCE.mIntent = new Intent(context, DaemonS.S2.class);
                    new Thread(() -> CoreManagerServer.INSTANCE.holdFileLock(context)).start();
                } else if (TextUtils.equals(processName, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_ASSIST}))) {
                    CoreManagerServer.INSTANCE.mNiceName = CoreManagerServer.PROC_ASSIST;
                    CoreManagerServer.INSTANCE.mLockerName = new File(context.getFilesDir(), CoreManagerServer.ZZY_ASSIST).getPath();
                    CoreManagerServer.INSTANCE.mIntent = new Intent(context, DaemonS.S3.class);
                    new Thread(() -> CoreManagerServer.INSTANCE.holdFileLock(context)).start();
                } else if (TextUtils.equals(processName, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_Z0}))) {
                    ProcessManager.fireNativeMatrix(context);
                } else if (TextUtils.equals(processName, TextUtils.join(":", new String[]{packageName, BuildConfig.MEDIA_ROUTER_PROCESS_NAME}))) {
                    uw1.m3875o(context);
                }

                if (BuildConfig.USE_LINKER) {
                    ProviderWakeHelper.wakeByAuth(context, context.getPackageName() + "." + BuildConfig.AUTH_8);
                }

                CoreManagerServer.INSTANCE.isInitKeepAlive = true;
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to fire: ", tr);
            }
        }
    }

    /**
     * 保活重生
     *
     * @param context
     */
    public static void reborn(Context context) {
        restoreLevel(context);
        reborn(context, sLevel);
    }

    /**
     * 保活重生
     *
     * @param context
     * @param level
     */
    public static void reborn(Context context, int level) {
        if (BuildConfig.FORCE_LOG) {
            L.d("reborn(): level = " + level);
        }
        sLevel = level;
        kill(context);
        fire(context, true, level);
    }

    /**
     * 杀死保活
     *
     * @param context
     */
    public static void kill(Context context) {
        CoreManagerServer.INSTANCE.setEnable(false);
        CoreManagerServer.INSTANCE.isInitKeepAlive = false;

        DJobService.schedule(context, false);
        LJobService.schedule(context, false);

//        Utils.setComponentState(context, false, DaemonS.S0.class);
//        Utils.setComponentState(context, false, DaemonS.S1.class);
//        Utils.setComponentState(context, false, DaemonS.S2.class);
//        Utils.setComponentState(context, false, DaemonS.S3.class);
//        Utils.setComponentState(context, false, DaemonS.S4.class);
//        Utils.setComponentState(context, false, DaemonS.S5.class);
//        Utils.setComponentState(context, false, DaemonS.S6.class);
//        Utils.setComponentState(context, false, DaemonS.S7.class);
//        if (BuildConfig.USE_LINKER) {
//            Utils.setComponentState(context, false, DaemonS.S8.class);
//        }
//        Utils.setComponentState(context, false, DJobService.class);
//        Utils.setComponentState(context, false, LJobService.class);

        Utils.killKeepProcesses(context);
    }

    /**
     * 保活是否启用
     *
     * @return
     */
    public static boolean isKeepEnabled() {
        return CoreManagerServer.INSTANCE.isEnabled();
    }

    public static void notifyDaemonServiceStart(Context context) {
        RevivalCallback callback = sRevivalCallback;
        if (callback == null || context == null) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - sLastDaemonNotifyMs.get() < DAEMON_NOTIFY_INTERVAL_MS) {
            return;
        }
        sLastDaemonNotifyMs.set(now);
        try {
            callback.onDaemonServiceStart(context.getApplicationContext());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("notifyDaemonServiceStart: ", tr);
            }
        }
    }

    public static void schedulePulse(Context context) {
        PulseScheduleCallback callback = sPulseSchedule;
        if (callback == null || context == null) {
            return;
        }
        try {
            callback.schedulePulse(context.getApplicationContext());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("schedulePulse: ", tr);
            }
        }
    }

    public static void invalidateProbeCache() {
        ProbeInvalidateCallback callback = sProbeInvalidate;
        if (callback == null) {
            return;
        }
        try {
            callback.invalidateProbeCache();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("invalidateProbeCache: ", tr);
            }
        }
    }

    public static void notifyMainRevival(Context context) {
        MainRevivalCallback callback = sMainRevivalCallback;
        if (callback == null || context == null) {
            return;
        }
        try {
            callback.onMainProcessWake(context.getApplicationContext());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("notifyMainRevival: ", tr);
            }
        }
    }

    /** :z0 SilentVideo 存活期间定期触发 sync 豁免脉冲（MIUI 静置会清 exemption）。 */
    public static void notifySyncExemptionPulse(Context context) {
        SyncExemptionPulseCallback callback = sSyncExemptionPulse;
        if (callback == null || context == null) {
            return;
        }
        try {
            callback.onSyncExemptionPulse(context.getApplicationContext());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("notifySyncExemptionPulse: ", tr);
            }
        }
    }

    /**
     * 是否是主进程
     *
     * @param context
     * @return
     */
    public static boolean inMainProcess(Context context) {
        return Utils.inMainProcess(context);
    }

    /**
     * 保活是否已建立
     *
     * @param context
     * @return
     */
    public static boolean isKeepRunning(Context context) {
        return Utils.isKeepRunning(context);
    }

    /**
     * 是否是辅助进程
     *
     * @param context
     * @return
     */
    public static boolean inAssistProcess(Context context) {
        return Utils.inAssistProcess(context);
    }

    /**
     * 是否是守护进程
     *
     * @param context
     * @return
     */
    public static boolean inDaemonProcess(Context context) {
        return Utils.inDaemonProcess(context);
    }

    /**
     * 是否是服务进程
     *
     * @param context
     * @return
     */
    public static boolean inServiceProcess(Context context) {
        return Utils.inServiceProcess(context);
    }

//    /**
//     * 启动 Activity（支持后台启动）
//     *
//     * @param context
//     * @param activityClass
//     */
//    @Keep
//    public static void start(Context context, Class<? extends Activity> activityClass) {
//        Intent intent = new Intent(context, activityClass);
//        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_NO_ANIMATION | Intent.FLAG_RECEIVER_FOREGROUND | Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT);
//        start(context, intent);
//    }
//
//    /**
//     * 启动 Activity（支持后台启动）
//     *
//     * @param context
//     * @param activityClass
//     * @param flags
//     */
//    @Keep
//    public static void start(Context context, Class<? extends Activity> activityClass, int flags) {
//        Intent intent = new Intent(context, activityClass);
//        intent.addFlags(flags);
//        start(context, intent);
//    }
//
//    /**
//     * 启动 Activity（支持后台启动）
//     *
//     * @param context
//     * @param intent
//     */
//    @Keep
//    public static void start(Context context, Intent intent) {
//        Reflect.on("com.adscore.ServiceMonitor").call("onCreate", context, intent);
//    }
}
