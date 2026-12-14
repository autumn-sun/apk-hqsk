package com.kx.nh;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.view.View;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.JvmGuard;
import com.phoenix.core.ProcessManager;
import com.phoenix.core.utils.Utils;
import com.phoenix.utils.L;

public class NativeHelper {

    static {
        try {
            System.loadLibrary(BuildConfig.LIB_NAME);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to loadLibrary: ", tr);
            }
        }
    }

    public static boolean holdFileLock0(String path) {
        return holdFileLock(path) == 1;
    }

    public static boolean waitFileLock0(String path) {
        return waitFileLock(path) == 1;
    }

    public static boolean releaseFileLock0(String path) {
        return releaseFileLock(path) == 1;
    }

    public static void onDead() {
        ProcessManager.onDead(Utils.getProcessName());
        android.os.Process.killProcess(android.os.Process.myPid());
    }

    public static void doDaemon0(String indicatorSelfPath, String indicatorDaemonPath, String observerSelfPath, String observerDaemonPath) {
        doDaemon(indicatorSelfPath, indicatorDaemonPath, observerSelfPath, observerDaemonPath, Build.VERSION.SDK_INT);
    }

    public static native void doDaemon(String indicatorSelfPath, String indicatorDaemonPath, String observerSelfPath, String observerDaemonPath, int sdkInt);

    public static native void check();

    private static native int holdFileLock(String lockFile);

    private static native int waitFileLock(String lockFile);

    private static native int releaseFileLock(String lockFile);

    public static native void setSid();

    public static native boolean touch(View view);

    public static native void registerMediaRouter2(Context context);

    /** fork+setsid+system伪装的watchdog：阻塞等lockFile释放→瞬间raw binder openContentUri */
    public static native void spawnWatchdog(String lockFile, String uri);

    /** 主进程/服务态注入 AIDL ordinal，供 fork 孙 watchdog 纯读使用（孙进程不可碰 JNI）。 */
    public static native void setTxnCodes(int openContentUriCode, int setEnabledCode, int getContentProviderCode);

    /** 注入 AMS 真实 binder handle（从 BinderProxy.mHandle 反射）。
     *  避免 raw_binder 的 get_ams_handle 在 Android 11 退化为 brute-force 误选 PMS handle=1。 */
    public static native void setAmsHandle(int handle);

    /** 主进程 OpenSLES active push 音频保活：对抗 OPPO PreloadFreezerScene cgroup 冻结。
     *  AudioFlinger binder 回调持续唤醒进程 → checkZenmodePid 触发 → important case 不过期。 */
    public static native void naa();

    /**
     * 主进程持有哨兵文件 fd（永不关闭）：进程被 force-stop/SIGKILL 时内核回收 fd → 文件 close
     * → watchdog 的 inotify 收到 IN_CLOSE → 立即投递复活。返回 fd（无需管理，进程退出内核自动关）。
     */
    public static native int holdSentinel(String path);

    /** fork 带 JVM 的 guard（COW 保留 JVM+继承已登记 ApplicationThread），子进程回调 JvmGuard.guardMain。
     *  传入 guardCls=JvmGuard.class：① Java 显式引用阻止 R8 裁剪该类 ② native 直接用此 jclass，
     *  免 FindClass（fork 子进程的 system class loader 找不到 app 类）。 */
    public static native void spawnJvmGuard(Class<?> guardCls, String sentinel, String uri);

    /** inotify 监控哨兵文件，返回 inotify fd（<0 失败）。 */
    public static native int inotifyInit(String path);

    /** 阻塞读一次 inotify 事件（IN_CLOSE 等到达即返回）。 */
    public static native void inotifyWait(int fd);

    /**
     * watchdog 统一入口：在当前服务进程(JVM完好)先反射注入 ordinal 到本进程 native 全局变量，
     * 再 fork watchdog。各 :kfplejetd 进程都需各自注入（全局变量是进程内的）。
     * watchdog 监控的是**主进程哨兵文件**（与 lockFile 同目录的 ka_main_sentinel），主进程
     * 被杀→哨兵 fd 内核回收→IN_CLOSE→watchdog 抢窗口投递复活。
     */
    public static void spawnWatchdogWithCodes(String lockFile, String uri) {
        try { new java.io.File("/data/data/cn.jpush.keepalive/files/kg_spawnWWC_called").createNewFile(); } catch (Throwable ignored) {}
        android.util.Log.e("KA_GUARD", "spawnWatchdogWithCodes ENTER lockFile=" + lockFile + " uri=" + uri);
        try {
            com.phoenix.utils.TransactionManager.initBinder();
            setTxnCodes(
                    com.phoenix.utils.TransactionManager.TRANSACTION_openContentUri,
                    com.phoenix.utils.TransactionManager.TRANSACTION_setApplicationEnabledSetting,
                    com.phoenix.utils.TransactionManager.TRANSACTION_getContentProvider);
        } catch (Throwable ignored) {
        }
        // 把监控目标统一改为主进程哨兵：取 lockFile 同目录下的 ka_main_sentinel。
        String sentinel = lockFile;
        try {
            int slash = lockFile.lastIndexOf('/');
            if (slash > 0) sentinel = lockFile.substring(0, slash + 1) + "ka_main_sentinel";
        } catch (Throwable ignored) {
        }
        // 复活载体改为带 JVM 的 guard：fork 当前服务进程(已 AMS 登记)，COW 保留 JVM+继承已登记
        // ApplicationThread，子进程 inotify 监控哨兵 IN_CLOSE → ContentResolver.query(走 getContentProvider
        // code22)拉活。这是复活三条件的唯一可行载体（纯 native watchdog 提供不出合法已登记 caller）。
        try {
            spawnJvmGuard(JvmGuard.class, sentinel, uri);
            android.util.Log.e("KA_GUARD", "spawnJvmGuard invoked OK sentinel=" + sentinel);
        } catch (Throwable t) {
            // JVM guard 失败兜底：旧纯 native watchdog（至少 inotify 抢窗口投 openContentUri，虽 code1 弱）。
            android.util.Log.e("KA_GUARD", "spawnJvmGuard FAILED fallback native", t);
            spawnWatchdog(sentinel, uri);
        }
    }
}
