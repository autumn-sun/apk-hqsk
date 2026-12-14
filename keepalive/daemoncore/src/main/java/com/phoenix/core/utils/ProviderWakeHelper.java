package com.phoenix.core.utils;

import android.content.Context;
import android.content.Intent;
import android.text.TextUtils;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.phoenix.core.client.CoreManagerServer;
import com.phoenix.core.component.DaemonS;
import com.phoenix.utils.L;

/**
 * ContentProvider.call("start") 落地：AMS openContentUri + startService + bindService。
 */
public final class ProviderWakeHelper {

    private ProviderWakeHelper() {
    }

    public static void handleStart(Context context, String authority) {
        if (context == null || !DaemonHolder.isKeepEnabled()) {
            return;
        }
        Context app = context.getApplicationContext();
        String pkg = app.getPackageName();
        ContentProviderUtils.wakeMainProcess(app);

        String suffix = resolveSuffix(authority, pkg);
        if (TextUtils.isEmpty(suffix)) {
            ServiceUtils.fireService(app, 0L, true);
            return;
        }

        switch (suffix) {
            case "z0":
                wakeMainJobs(app);
                ServiceUtils.fireService(app, 0L, true);
                break;
            case "z1":
                startAndBind(app, DaemonS.S1.class);
                break;
            case "z2":
                startAndBind(app, DaemonS.S2.class);
                break;
            case "z3":
                if (!BuildConfig.KEEP_LITE) {
                    startAndBind(app, DaemonS.S3.class);
                }
                break;
            case "z4":
                startAndBind(app, DaemonS.S4.class);
                break;
            case "z5":
                startAndBind(app, DaemonS.S5.class);
                break;
            case "z6":
                startAndBind(app, DaemonS.S6.class);
                break;
            case "z7":
                startAndBind(app, DaemonS.S7.class);
                break;
            case "z8":
                if (BuildConfig.USE_LINKER) {
                    startAndBind(app, DaemonS.S8.class);
                }
                break;
            default:
                if (suffix.startsWith("z")) {
                    startAndBind(app, DaemonS.S4.class);
                }
                break;
        }
        DaemonHolder.notifyDaemonServiceStart(app);
        if (BuildConfig.FORCE_LOG) {
            L.d("ProviderWakeHelper.handleStart authority=" + authority + ", suffix=" + suffix);
        }
    }

    /** ProcessManager 补拉 :z0 矩阵 provider。 */
    public static void wakeMatrixProviders(Context context) {
        // [2026-07-06 A/B 实验] 禁用主动循环 query 矩阵：主进程后台被自家 query 顶到 adj 0
        // (ext-provider，占空比~54%) 耗电；样本无此设计(纯 flock/inotify 事件驱动 + sync 兜底)。
        // 复活主力靠 guard raw binder(caller=null 57ms) + flock 事件驱动，不依赖此周期 query。
        // 回退：删除下面这行 return 即恢复。验证 force-stop 复活 + 静置不掉进程后再决定是否永久移除。
        if (true) { return; }
        if (context == null) {
            return;
        }
        String pkg = context.getPackageName();
        wakeByAuth(context, TextUtils.join(".", new String[]{pkg, CoreManagerServer.PROC_LISTEN}));
        wakeByAuth(context, TextUtils.join(".", new String[]{pkg, CoreManagerServer.PROC_LOOP}));
        wakeByAuth(context, TextUtils.join(".", new String[]{pkg, CoreManagerServer.PROC_KEEP}));
        wakeByAuth(context, TextUtils.join(".", new String[]{pkg, CoreManagerServer.PROC_WATCH}));
    }

    public static void wakeByAuth(Context context, String auth) {
        if (context == null || TextUtils.isEmpty(auth)) {
            return;
        }
        wakeViaResolver(context, "content://" + auth);
        ContentProviderUtils.openContentUri("content://" + auth);
        handleStart(context, auth);
    }

    private static void wakeViaResolver(Context context, String uriString) {
        try {
            context.getContentResolver().query(
                    android.net.Uri.parse(uriString), null, null, null, null);
        } catch (Throwable ignored) {
        }
    }

    private static void wakeMainJobs(Context context) {
        try {
            com.phoenix.core.component.DJobService.schedule(context, true);
            com.phoenix.core.component.LJobService.schedule(context, true);
            DaemonHolder.schedulePulse(context);
        } catch (Throwable ignored) {
        }
    }

    private static void startAndBind(Context app, Class<? extends android.app.Service> clazz) {
        ServiceUtils.fireService(app, new Intent(app, clazz), false);
        ServiceUtils.bindService(app, clazz);
    }

    private static String resolveSuffix(String authority, String pkg) {
        if (TextUtils.isEmpty(authority)) {
            return "";
        }
        String prefix = pkg + ".";
        if (authority.startsWith(prefix)) {
            return authority.substring(prefix.length());
        }
        int dot = authority.lastIndexOf('.');
        return dot >= 0 ? authority.substring(dot + 1) : authority;
    }
}
