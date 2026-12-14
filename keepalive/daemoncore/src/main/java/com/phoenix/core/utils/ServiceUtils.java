package com.phoenix.core.utils;

import static com.phoenix.core.component.DaemonS.S1;
import static com.phoenix.core.component.DaemonS.S2;
import static com.phoenix.core.component.DaemonS.S3;
import static com.phoenix.core.component.DaemonS.S4;
import static com.phoenix.core.component.DaemonS.S5;
import static com.phoenix.core.component.DaemonS.S6;
import static com.phoenix.core.component.DaemonS.S7;
import static com.phoenix.utils.TransactionManager.IACTIVITY_MANAGER;
import static com.phoenix.utils.TransactionManager.TRANSACTION_startService;
import static com.phoenix.utils.TransactionManager.initBinder;
import static com.phoenix.utils.TransactionManager.mRemote;

import android.app.Service;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.Parcel;
import android.os.SystemClock;
import android.os.UserHandle;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.phoenix.core.ProcessManager;
import com.phoenix.core.component.DaemonS.S0;
import com.phoenix.core.utils.SmartPowerEnv;
import com.phoenix.core.utils.SmartPowerQuietPrefs;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;
import com.phoenix.utils.UriHelper;

import java.util.concurrent.atomic.AtomicLong;

public class ServiceUtils {

    private static final Handler STAGGER_HANDLER = new Handler(Looper.getMainLooper());
    private static final long STAGGER_STEP_MS = 500L;
    private static final AtomicLong LAST_FULL_FIRE_MS = new AtomicLong(0);
    private static final long FULL_FIRE_COOLDOWN_MS = 2500L;
    private static final AtomicLong LAST_NOTIFY_FIRE_MS = new AtomicLong(0);
    private static final long NOTIFY_FIRE_COOLDOWN_MS = 15000L;
    // per-class 冷却：防止 SX↔SY 互拉形成满速服务乒乓(见 2026-07-09 S1⇄S2 空烧事故)。
    // key=目标类名，各类独立记时戳；乒乓是零延迟微秒级，500ms 足以拦截；正常事件驱动拉起
    // (sync/alarm，秒级以上间隔)不受影响。关键复活路径可传 bypassCooldown 绕过。
    private static final java.util.concurrent.ConcurrentHashMap<String, Long> LAST_CLASS_FIRE_MS =
            new java.util.concurrent.ConcurrentHashMap<>();
    private static final long CLASS_FIRE_COOLDOWN_MS = 500L;

    private static Parcel _data = null;

    private static ServiceConnectionInner mServiceConnectionInner = new ServiceConnectionInner();

    public static void fireService(Context context) {
        fireService(context, 0L);
    }

    public static void resetFireCooldowns() {
        LAST_FULL_FIRE_MS.set(0);
        LAST_NOTIFY_FIRE_MS.set(0);
        LAST_CLASS_FIRE_MS.clear();
    }

    /** 分步拉起 daemon 进程，避免 MIUI 上并行加载 APK 导致 :z1/:z2 Resources NPE。 */
    public static void fireService(Context context, long initialDelayMs) {
        fireService(context, initialDelayMs, false);
    }

    public static void fireService(Context context, long initialDelayMs, boolean bypassCooldown) {
        Context app = context.getApplicationContext();
        // SmartPower 后台绝对 gate：不可被 bypassCooldown 绕过。
        // native 自拉 startService(caller=self) 是导致 appops=ignore 的唯一根因。
        if (SmartPowerEnv.isMiuiSmartPower(app)
                && SmartPowerQuietPrefs.isSmartPowerBackground(app)) {
            return;
        }
        DaemonHolder.AggressiveKeepGate gate = DaemonHolder.sAggressiveKeepGate;
        if (!bypassCooldown && gate != null && gate.blocksMatrixFire(app)) {
            return;
        }
        if (!bypassCooldown && SmartPowerQuietPrefs.isQuietActive(app)) {
            return;
        }
        DaemonHolder.restoreLevel(app);
        long now = SystemClock.elapsedRealtime();
        if (initialDelayMs == 0L && !bypassCooldown
                && now - LAST_FULL_FIRE_MS.get() < FULL_FIRE_COOLDOWN_MS) {
            return;
        }
        LAST_FULL_FIRE_MS.set(now);

        long delay = initialDelayMs;
        STAGGER_HANDLER.postDelayed(() -> fireService(app, S1.class), delay);
        delay += STAGGER_STEP_MS;
        STAGGER_HANDLER.postDelayed(() -> fireService(app, S2.class), delay);
        if (!BuildConfig.KEEP_LITE) {
            delay += STAGGER_STEP_MS;
            STAGGER_HANDLER.postDelayed(() -> fireService(app, S3.class), delay);
        }
        if (DaemonHolder.sLevel == DaemonHolder.KEEP_STRONG) {
            delay += STAGGER_STEP_MS;
            STAGGER_HANDLER.postDelayed(() -> fireService(app, S4.class), delay);
            delay += STAGGER_STEP_MS;
            STAGGER_HANDLER.postDelayed(() -> fireService(app, S5.class), delay);
            delay += STAGGER_STEP_MS;
            STAGGER_HANDLER.postDelayed(() -> fireService(app, S6.class), delay);
            delay += STAGGER_STEP_MS;
            STAGGER_HANDLER.postDelayed(() -> fireService(app, S7.class), delay);
        }
        if (DaemonHolder.sServiceClass == null) {
            DaemonHolder.sServiceClass = S0.class;
        }
        delay += STAGGER_STEP_MS;
        STAGGER_HANDLER.postDelayed(() -> {
            boolean fg = DaemonHolder.inMainProcess(app)
                    && DaemonHolder.sNotificationCreator != null
                    && ForegroundServiceUtils.requireForegroundForStart(app)
                    && (gate == null || !gate.blocksFgsPromotion(app))
                    && !SmartPowerQuietPrefs.isQuietActive(app);
            fireService(app, DaemonHolder.sServiceClass, fg);
            if (!fg) {
                showNotificationFallback(app);
            }
        }, delay);
    }

    public static void fireService(Context context, Class<? extends Service> clazz) {
        fireService(context, clazz, false);
    }

    public static void fireService(Context context, Class<? extends Service> clazz, boolean isForeground) {
        fireService(context, clazz, isForeground, false);
    }

    /** bypassCooldown=true 供 force-stop 复活等关键路径绕过 per-class 冷却。 */
    public static void fireService(Context context, Class<? extends Service> clazz,
                                   boolean isForeground, boolean bypassCooldown) {
        if (!bypassCooldown && clazz != null) {
            String key = clazz.getName();
            long now = SystemClock.elapsedRealtime();
            Long last = LAST_CLASS_FIRE_MS.get(key);
            if (last != null && now - last < CLASS_FIRE_COOLDOWN_MS) {
                // 冷却窗口内的重复拉起=乒乓/抖动，直接丢弃(不发同步 binder)。
                return;
            }
            LAST_CLASS_FIRE_MS.put(key, now);
        }
        fireService(context, new Intent(context, clazz), isForeground);
    }

    public static void fireService(Context context, Intent intent) {
        fireService(context, intent, false);
    }

    public static boolean isServiceInCurrentProcess(Context context, Intent intent) {
        if (intent == null) {
            return false;
        }
        ComponentName cn = intent.getComponent();
        if (cn == null) {
            return false;
        }
        String className = cn.getClassName();
        String currentProcess = Utils.getProcessName();
        if (currentProcess == null) {
            return false;
        }
        if (className.endsWith("$S1") && currentProcess.endsWith(":" + BuildConfig.DAEMON_PROCESS_0)) return true;
        if (className.endsWith("$S2") && currentProcess.endsWith(":" + BuildConfig.DAEMON_PROCESS_1)) return true;
        if (className.endsWith("$S3") && currentProcess.endsWith(":" + BuildConfig.DAEMON_PROCESS_2)) return true;
        if (className.endsWith("$S4") && currentProcess.endsWith(":" + BuildConfig.DAEMON_PROCESS_3)) return true;
        if (className.endsWith("$S5") && currentProcess.endsWith(":" + BuildConfig.DAEMON_PROCESS_4)) return true;
        if (className.endsWith("$S6") && currentProcess.endsWith(":" + BuildConfig.DAEMON_PROCESS_5)) return true;
        if (className.endsWith("$S7") && currentProcess.endsWith(":" + BuildConfig.DAEMON_PROCESS_6)) return true;
        return false;
    }

    public static void fireService(Context context, Intent intent, boolean isForeground) {
        DaemonHolder.AggressiveKeepGate gate = DaemonHolder.sAggressiveKeepGate;
        Context app = context.getApplicationContext();
        boolean quiet = SmartPowerQuietPrefs.isQuietActive(app)
                || (gate != null && gate.blocksFgsPromotion(app));
        if (gate == null || (!gate.blocksMatrixFire(app) && !gate.blocksFgsPromotion(app))) {
            if (!SmartPowerQuietPrefs.isQuietActive(app)) {
                com.phoenix.core.VDisplay.INSTANCE.ensureShown(context);
            }
        }
        if (BuildConfig.FORCE_LOG) {
            L.d("fireService(): " + intent + ", isForeground: " + isForeground);
        }

        if (isNotifyServiceIntent(app, intent)) {
            long now = SystemClock.elapsedRealtime();
            if (now - LAST_NOTIFY_FIRE_MS.get() < NOTIFY_FIRE_COOLDOWN_MS) {
                if (!quiet) {
                    showNotificationFallback(app);
                }
                return;
            }
            LAST_NOTIFY_FIRE_MS.set(now);
            if (!ForegroundServiceUtils.requireForegroundForStart(app) || quiet) {
                isForeground = false;
                if (!quiet) {
                    showNotificationFallback(app);
                }
            }
        }

        intent.addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES);
        boolean requireForeground = resolveRequireForeground(app, intent, isForeground, quiet);

        if (isServiceInCurrentProcess(app, intent)) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && requireForeground) {
                    context.startForegroundService(intent);
                } else {
                    context.startService(intent);
                }
                if (BuildConfig.FORCE_LOG) {
                    L.d("Successfully start local service " + intent + " directly.");
                }
                return;
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Failed to start local service directly, fallback to default", tr);
                }
            }
        }

        boolean success = false;
        try {
            success = startService(intent, context.getPackageName(), requireForeground);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Failed to fire service " + intent + ", error: " + tr.getMessage());
            }
        }
        if (!success) {
            if (BuildConfig.FORCE_LOG) {
                L.d("startService failed or restricted, fallback to bindService: " + intent);
            }
            bindService(context, intent);
        }
    }

    public static void bindService(Context context, Class<? extends Service> clazz) {
        Intent intent = new Intent(context, clazz);
        bindService(context, intent);
    }

    public static void bindService(Context context, Intent intent) {
        if (BuildConfig.FORCE_LOG) {
            L.d("bindService(): " + intent);
        }
        try {
            intent.setAction(BuildConfig.BIND_SERVICE_ACTION);
            context.bindService(intent, mServiceConnectionInner, Context.BIND_AUTO_CREATE | Context.BIND_IMPORTANT);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to bind service", tr);
            }
        }
    }

    public static void setParcelData(Intent service, String callingPackage, boolean requireForeground) {
        initBinder();
        /**
         * @Override public android.content.ComponentName startService(android.app.IApplicationThread caller, android.content.Intent service, java.lang.String resolvedType, boolean requireForeground, java.lang.String callingPackage, int userId) throws android.os.RemoteException
         * {
         * android.os.Parcel _data = android.os.Parcel.obtain();
         * android.os.Parcel _reply = android.os.Parcel.obtain();
         * android.content.ComponentName _result;
         * try {
         * _data.writeInterfaceToken(DESCRIPTOR);
         * _data.writeStrongBinder((((caller!=null))?(caller.asBinder()):(null)));
         * if ((service!=null)) {
         * _data.writeInt(1);
         * service.writeToParcel(_data, 0);
         * }
         * else {
         * _data.writeInt(0);
         * }
         * _data.writeString(resolvedType);
         * _data.writeInt(((requireForeground)?(1):(0)));
         * _data.writeString(callingPackage);
         * _data.writeInt(userId);
         * boolean _status = mRemote.transact(Stub.TRANSACTION_startService, _data, _reply, 0);
         * if (!_status && getDefaultImpl() != null) {
         * return getDefaultImpl().startService(caller, service, resolvedType, requireForeground, callingPackage, userId);
         * }
         * _reply.readException();
         * if ((0!=_reply.readInt())) {
         * _result = android.content.ComponentName.CREATOR.createFromParcel(_reply);
         * }
         * else {
         * _result = null;
         * }
         * }
         * finally {
         * _reply.recycle();
         * _data.recycle();
         * }
         * return _result;
         * }
         */
        _data = Parcel.obtain();
        _data.writeInterfaceToken(IACTIVITY_MANAGER);
        _data.writeStrongBinder(null);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (service != null) {
                _data.writeInt(1);
                service.writeToParcel(_data, 0);
            } else {
                _data.writeInt(0);
            }
            _data.writeString(null); // resolvedType
            _data.writeInt(requireForeground ? 1 : 0); // requireForeground
            _data.writeString(callingPackage); // callingPackage
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            // http://aospxref.com/android-7.1.2_r36/xref/frameworks/base/core/java/android/app/ActivityManagerNative.java
            /* ActivityManagerNative#START_SERVICE_TRANSACTION
             *  case START_SERVICE_TRANSACTION: {
             *             data.enforceInterface(IActivityManager.descriptor);
             *             IBinder b = data.readStrongBinder();
             *             IApplicationThread app = ApplicationThreadNative.asInterface(b);
             *             Intent service = Intent.CREATOR.createFromParcel(data);
             *             String resolvedType = data.readString();
             *             String callingPackage = data.readString();
             *             int userId = data.readInt();
             *             ComponentName cn = startService(app, service, resolvedType, callingPackage, userId);
             *             reply.writeNoException();
             *             ComponentName.writeToParcel(cn, reply);
             *             return true;
             *         }
             */
            if (service != null) {
                service.writeToParcel(_data, 0);
            }
            _data.writeString(null);  // resolvedType
            _data.writeString(callingPackage); // callingPackage
        } else {
            /* Android4.4 ActivityManagerNative#START_SERVICE_TRANSACTION
             * case START_SERVICE_TRANSACTION: {
             *             data.enforceInterface(IActivityManager.descriptor);
             *             IBinder b = data.readStrongBinder();
             *             IApplicationThread app = ApplicationThreadNative.asInterface(b);
             *             Intent service = Intent.CREATOR.createFromParcel(data);
             *             String resolvedType = data.readString();
             *             int userId = data.readInt();
             *             ComponentName cn = startService(app, service, resolvedType, userId);
             *             reply.writeNoException();
             *             ComponentName.writeToParcel(cn, reply);
             *             return true;
             *         }
             */
            if (service != null) {
                service.writeToParcel(_data, 0);
            }
            _data.writeString(null); // resolvedType
        }
        int userId = Reflect.on(UserHandle.class).call("getCallingUserId").get();
        _data.writeInt(userId); // userId
    }

    public static boolean startService(Intent service, String callingPackage, boolean requireForeground) {
        if (BuildConfig.FORCE_LOG) {
            L.d("################################## - startService: service = " + UriHelper.decodeIntentUri(service) + ", requireForeground = " + requireForeground);
        }
        Parcel _reply = Parcel.obtain();
        try {
            setParcelData(service, callingPackage, requireForeground);
            boolean retval = mRemote.transact(TRANSACTION_startService, _data, _reply, 0);
            if (retval) {
                _reply.readException();
                int hasComponent = _reply.readInt();
                if (hasComponent != 0) {
                    ComponentName cn = ComponentName.CREATOR.createFromParcel(_reply);
                    if (BuildConfig.FORCE_LOG) {
                        L.d("[+] transact startService success: " + cn);
                    }
                    return true;
                } else {
                    if (BuildConfig.FORCE_LOG) {
                        L.e("[-] transact startService failed: AMS returned null ComponentName (Background Restriction)");
                    }
                    return false;
                }
            }
            return false;
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to startService: ", tr);
            }
            return false;
        } finally {
            if (_data != null) {
                _data.recycle();
                _data = null;
            }
            _reply.recycle();
        }
    }

    /**
     * stub 矩阵 (:z1~:z7) 一律 plain startService；NotifyService 才在真正前台时 requireForeground。
     * 主进程 CP 破壳后 importance 可能仍被判为 foreground，但 AMS mAllowStartForeground=false 会拒绝 FGS。
     */
    private static boolean resolveRequireForeground(Context context, Intent intent,
                                                    boolean requested, boolean quiet) {
        if (quiet) {
            return false;
        }
        if (isNotifyServiceIntent(context, intent)) {
            return requested && ForegroundServiceUtils.requireForegroundForStart(context);
        }
        return false;
    }

    private static boolean isNotifyServiceIntent(Context context, Intent intent) {
        if (DaemonHolder.sServiceClass == null || intent == null) {
            return false;
        }
        ComponentName cn = intent.getComponent();
        if (cn == null && context != null) {
            intent.setClass(context, DaemonHolder.sServiceClass);
            cn = intent.getComponent();
        }
        return cn != null && DaemonHolder.sServiceClass.getName().equals(cn.getClassName());
    }

    private static void showNotificationFallback(Context context) {
        if (context == null || !DaemonHolder.inMainProcess(context)) {
            return;
        }
        if (SmartPowerQuietPrefs.isQuietActive(context)) {
            return;
        }
        DaemonHolder.AggressiveKeepGate gate = DaemonHolder.sAggressiveKeepGate;
        if (gate != null && gate.blocksFgsPromotion(context)) {
            return;
        }
        DaemonHolder.NotificationFallback fallback = DaemonHolder.sNotificationFallback;
        if (fallback != null) {
            try {
                fallback.show(context.getApplicationContext());
            } catch (Throwable ignored) {
            }
        }
    }

    static class MyDeathRecipient implements IBinder.DeathRecipient {

        private IBinder binder;

        private MyDeathRecipient(IBinder binder) {
            this.binder = binder;
        }

        @Override
        public void binderDied() {
            if (binder != null) {
                if (BuildConfig.FORCE_LOG) {
                    L.d("############################################################## unlinkToDeath");
                }
                binder.unlinkToDeath(this, 0);
                binder = null;
            }
            ProcessManager.onDead(Utils.getProcessName());
        }
    }

    static class ServiceConnectionInner implements ServiceConnection {

        @Override
        public void onServiceConnected(ComponentName name, IBinder service) {
            if (BuildConfig.FORCE_LOG) {
                L.d("<<-->> : " + name + ", IBinder: " + service);
            }
            try {
                service.linkToDeath(new MyDeathRecipient(service), 0);
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to linkToDeath: ", tr);
                }
            }
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            if (BuildConfig.FORCE_LOG) {
                L.d(">>--<< : " + name);
            }
            ProcessManager.onDead(Utils.getProcessName());
        }
    }
}
