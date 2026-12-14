package com.phoenix.core;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;


import com.phoenix.core.client.CoreManagerServer;
import com.phoenix.core.utils.ContentProviderUtils;
import com.phoenix.core.utils.ProviderWakeHelper;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.core.utils.SmartPowerEnv;
import com.phoenix.core.utils.SmartPowerQuietPrefs;
import com.phoenix.utils.ContextUtils;
import com.phoenix.utils.L;

import java.io.File;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import com.kx.nh.NativeHelper;

public class ProcessManager {

    private static Context mContext;
    private static final Handler REBORN_HANDLER = new Handler(Looper.getMainLooper());
    private static final AtomicLong LAST_ON_DEAD_MS = new AtomicLong(0);
    private static final AtomicBoolean NATIVE_MATRIX_STARTED = new AtomicBoolean(false);
    private static final long ON_DEAD_COOLDOWN_MS = 3000L;

    static class KeepThread extends Thread {
        private Context mContext;

        KeepThread(Context context0) {
            mContext = context0;
        }

        @Override
        public void run() {
            File file0 = mContext.getDir("A4757D7419FF3B48E92E90596F0E7548", 0);
            NativeHelper.doDaemon0(new File(file0, "lock1").getAbsolutePath(), new File(file0, "lock2").getAbsolutePath(), new File(file0, "lock3").getAbsolutePath(), new File(file0, "lock4").getAbsolutePath());
        }
    }

    static class ListenThread extends Thread {
        private Context mContext;

        ListenThread(Context context0) {
            mContext = context0;
        }

        @Override
        public void run() {
            File file0 = mContext.getDir("A4757D7419FF3B48E92E90596F0E7548", 0);
            NativeHelper.doDaemon0(new File(file0, "lock5").getAbsolutePath(), new File(file0, "lock6").getAbsolutePath(), new File(file0, "lock7").getAbsolutePath(), new File(file0, "lock8").getAbsolutePath());
        }
    }

    static class LoopThread extends Thread {
        private Context mContext;

        LoopThread(Context context0) {
            mContext = context0;
        }

        @Override
        public void run() {
            File file0 = mContext.getDir("A4757D7419FF3B48E92E90596F0E7548", 0);
            NativeHelper.doDaemon0(new File(file0, "lock6").getAbsolutePath(), new File(file0, "lock5").getAbsolutePath(), new File(file0, "lock8").getAbsolutePath(), new File(file0, "lock7").getAbsolutePath());
        }
    }

    static class WatchThread extends Thread {
        private Context mContext;

        WatchThread(Context context0) {
            mContext = context0;
        }

        @Override
        public void run() {
            File file0 = mContext.getDir("A4757D7419FF3B48E92E90596F0E7548", 0);
            NativeHelper.doDaemon0(new File(file0, "lock2").getAbsolutePath(), new File(file0, "lock1").getAbsolutePath(), new File(file0, "lock4").getAbsolutePath(), new File(file0, "lock3").getAbsolutePath());
        }
    }

    public static void fire(Context context0) {
        mContext = context0;
        // provider query 不触发 AutoStartManager 记账，SmartPower 后台可放行。
        REBORN_HANDLER.postDelayed(() -> ProviderWakeHelper.wakeMatrixProviders(context0), 3500L);
    }

    /** 在 :z0 进程中启动全部 4 条 native daemon 线程，防重复启动。 */
    public static void fireNativeMatrix(Context context0) {
        // SmartPower 机型不起 native daemon 矩阵：其持续 provider/进程探测会把 main 钉在
        // adj=0 "(provider)"，阻断 inactive→idle→hibernation，whitelist 拿到即被移除。
        // 改靠系统 sync/account 复活（对标样本，样本无 native 矩阵）。
        if (SmartPowerEnv.isMiuiSmartPower(context0)) {
            return;
        }
        mContext = context0;
        DaemonHolder.AggressiveKeepGate gate = DaemonHolder.sAggressiveKeepGate;
        if (gate != null && gate.blocksMatrixFire(context0)) {
            return;
        }
        if (gate != null && gate.blocksFgsPromotion(context0)) {
            return;
        }
        if (!NATIVE_MATRIX_STARTED.compareAndSet(false, true)) {
            return;
        }
        fireListen(context0);
        fireLoop(context0);
        fireKeep(context0);
        fireWatch(context0);
    }

    public static void resetNativeMatrix() {
        NATIVE_MATRIX_STARTED.set(false);
    }

    // ===== A/B 实测开关(2026-07-03)：禁用 flock native daemon 矩阵 =====
    // 实测证据:flock矩阵在当前架构纯负担——①do_daemon fork孙进程allow_jni=false,onDead
    // 复活回调根本不执行 ②子进程日常存活靠START_STICKY+服务互拉(不依赖flock) ③force-stop/
    // 一键清理/kill单进程复活全靠inotify guard(getContentProvider),flock三场景全失败 ④唯一
    // 产出=8个system(PPID=1)孙进程泄漏+启动期50ms轮询。此开关切断全部flock孙进程spawn,
    // 保留do_daemon native代码不删(改false即秒回滚)。验证纯inotify方案复活率+进程稳定性。
    // N-guard 冗余矩阵已替代 flock do_daemon 矩阵(整合flock多进程增益+inotify高效复活,稳定N=3不震荡)。
    private static final boolean ENABLE_FLOCK_MATRIX = false;

    public static void fireListen(Context context0) {
        if (!ENABLE_FLOCK_MATRIX) return;
        mContext = context0;
        new ListenThread(context0).start();
    }

    public static void fireKeep(Context context0) {
        if (!ENABLE_FLOCK_MATRIX) return;
        mContext = context0;
        new KeepThread(context0).start();
    }

    public static void fireLoop(Context context0) {
        if (!ENABLE_FLOCK_MATRIX) return;
        mContext = context0;
        new LoopThread(context0).start();
    }

    public static void fireWatch(Context context0) {
        if (!ENABLE_FLOCK_MATRIX) return;
        mContext = context0;
        new WatchThread(context0).start();
    }

    /** @deprecated 请直接用 {@link ProviderWakeHelper#wakeByAuth} */
    public static void callProvider(Context context0, String auth) {
        ProviderWakeHelper.wakeByAuth(context0, auth);
    }

    public static void onDead(String processName) {
        if (processName == null || !processName.contains(":")) {
            return;
        }
        long now = SystemClock.elapsedRealtime();
        if (now - LAST_ON_DEAD_MS.get() < ON_DEAD_COOLDOWN_MS) {
            return;
        }
        LAST_ON_DEAD_MS.set(now);
        if (BuildConfig.FORCE_LOG) {
            L.d("WTF!!! Prepare to reborn...... : processName = " + processName);
        }
        String packageName = processName.substring(0, processName.indexOf(":"));
        if (BuildConfig.FORCE_LOG) {
            L.d("packageName = " + packageName);
        }

        Context context = mContext;
        if (context == null) {
            context = ContextUtils.createContext(packageName);
        }
        final Context rebornContext = context;

        ContentProviderUtils.openContentUri("content://" + packageName + "." + BuildConfig.AUTH_0);
        if (context != null) {
            ContentProviderUtils.wakeMainProcess(context);
        } else {
            ContentProviderUtils.wakeMainProcess(packageName);
        }
        CoreManagerServer.INSTANCE.isInitKeepAlive = false;
        resetNativeMatrix();
        DaemonHolder.invalidateProbeCache();

        if (rebornContext != null) {
            ServiceUtils.resetFireCooldowns();
            REBORN_HANDLER.postDelayed(() -> {
                VDisplay.INSTANCE.ensureShown(rebornContext);
                ServiceUtils.fireService(rebornContext, 0L, true);
                ProviderWakeHelper.wakeMatrixProviders(rebornContext);
                DaemonHolder.ProcessDeadCallback deadCallback = DaemonHolder.sProcessDeadCallback;
                if (deadCallback != null) {
                    try {
                        deadCallback.onProcessDead(rebornContext, processName);
                    } catch (Throwable ignored) {
                    }
                }
            }, 1000L);
        }
    }
}