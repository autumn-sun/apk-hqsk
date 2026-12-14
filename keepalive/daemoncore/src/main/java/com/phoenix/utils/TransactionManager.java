package com.phoenix.utils;

import android.os.IBinder;

import com.phoenix.core.BuildConfig;

public class TransactionManager {

    public static final String IACTIVITY_MANAGER = "android.app.IActivityManager";
    public static final String IACTIVITY_MANAGER_STUB = "android.app.IActivityManager$Stub";
    public static final String IPACKAGE_MANAGER_STUB = "android.content.pm.IPackageManager$Stub";
    public static int TRANSACTION_startService = -1;
    public static int TRANSACTION_bindService = -1;
    public static int TRANSACTION_startInstrumentation = -1;
    public static int TRANSACTION_openContentUri = -1;
    public static int TRANSACTION_getContentProvider = -1;
    public static int TRANSACTION_broadcastIntent = -1;
    public static int TRANSACTION_setApplicationEnabledSetting = -1;
    public static IBinder mRemote;

    private static int invoke(String s, String s1) {
        try {
            return Reflect.on(IACTIVITY_MANAGER_STUB).get(s);
        } catch (Throwable ignored) {
        }
        try {
            return Reflect.on(IACTIVITY_MANAGER).get(s1);
        } catch (Throwable ignored) {
            if (BuildConfig.FORCE_LOG) {
                L.d("Transaction code unavailable: " + s + " / " + s1);
            }
        }
        return -1;
    }

    private static int invokePm(String field) {
        try {
            return Reflect.on(IPACKAGE_MANAGER_STUB).get(field);
        } catch (Throwable ignored) {
            if (BuildConfig.FORCE_LOG) {
                L.d("PM transaction code unavailable: " + field);
            }
        }
        return -1;
    }

    /** Android 10+ 可能取不到 TRANSACTION_*，binder 拉活路径不可用。 */
    public static boolean canTransact() {
        initBinder();
        return mRemote != null && TRANSACTION_startService > 0;
    }

    public static void initBinder() {
        if (mRemote == null) {
            try {
                mRemote = Reflect.on("android.os.ServiceManager").call("getService", "activity").get();
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to initBinder", tr);
                }
            }
        }
        // 注：不再从 BinderProxy 反射 AMS handle 注入 native。
        // mRemote(BinderProxy) 内部是 native BpBinder 指针(mObject)，无 mHandle 字段(SDK30+)，
        // hashCode() 也非 handle——反射注定失败，且 hashCode()<10000 误判会注入错误 handle 污染 native。
        // native raw_binder 已能自查 servicemanager 拿本 fd 有效 handle(每 fd 现查,实测 OPPO SDK30
        // force-stop 复活通过)，故此处不再注入，避免高频刷屏 + 误注入风险。mRemote 仅供 Java 层事务用。
        if (BuildConfig.FORCE_LOG) {
            L.d("initBinder(), mRemote = " + mRemote);
        }

        if (TRANSACTION_startService == -1) {
            TRANSACTION_startService = invoke("TRANSACTION_startService", "START_SERVICE_TRANSACTION");
            if (BuildConfig.FORCE_LOG) {
                L.d("TRANSACTION_startService = " + TRANSACTION_startService);
            }
        }
        if (TRANSACTION_bindService == -1) {
            TRANSACTION_bindService = invoke("TRANSACTION_bindService", "BIND_SERVICE_TRANSACTION");
            if (BuildConfig.FORCE_LOG) {
                L.d("TRANSACTION_bindService = " + TRANSACTION_bindService);
            }
        }
        if (TRANSACTION_startInstrumentation == -1) {
            TRANSACTION_startInstrumentation = invoke("TRANSACTION_startInstrumentation", "START_INSTRUMENTATION_TRANSACTION");
            if (BuildConfig.FORCE_LOG) {
                L.d("TRANSACTION_startInstrumentation = " + TRANSACTION_startInstrumentation);
            }
        }
        if (TRANSACTION_openContentUri == -1) {
            TRANSACTION_openContentUri = invoke("TRANSACTION_openContentUri", "OPEN_CONTENT_URI_TRANSACTION");
            if (BuildConfig.FORCE_LOG) {
                L.d("TRANSACTION_openContentUri = " + TRANSACTION_openContentUri);
            }
        }
        if (TRANSACTION_getContentProvider == -1) {
            // getContentProvider 才是能拉起未启动 provider 宿主进程的事务（openContentUri 只开 fd 不拉进程）。
            TRANSACTION_getContentProvider = invoke("TRANSACTION_getContentProvider", "GET_CONTENT_PROVIDER_TRANSACTION");
            // 受 FORCE_LOG 控(原为强制 Log.e,复活多进程各打一次→1083行刷屏)。事务码解析后恒=22,非诊断必需。
            if (BuildConfig.FORCE_LOG) {
                L.d("TRANSACTION_getContentProvider = " + TRANSACTION_getContentProvider);
            }
        }
        if (TRANSACTION_broadcastIntent == -1) {
            TRANSACTION_broadcastIntent = invoke("TRANSACTION_broadcastIntent", "BROADCAST_INTENT_TRANSACTION");
            if (BuildConfig.FORCE_LOG) {
                L.d("TRANSACTION_broadcastIntent = " + TRANSACTION_broadcastIntent);
            }
        }
        if (TRANSACTION_setApplicationEnabledSetting == -1) {
            TRANSACTION_setApplicationEnabledSetting = invokePm("TRANSACTION_setApplicationEnabledSetting");
            if (BuildConfig.FORCE_LOG) {
                L.d("TRANSACTION_setApplicationEnabledSetting = " + TRANSACTION_setApplicationEnabledSetting);
            }
        }
    }
}