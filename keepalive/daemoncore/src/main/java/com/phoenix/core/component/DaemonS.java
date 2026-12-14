package com.phoenix.core.component;

import android.annotation.SuppressLint;
import android.app.Notification;
import android.app.NotificationManager;
import android.app.Service;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.pm.PackageManager;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Binder;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.text.TextUtils;


import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.kx.nh.NativeHelper;
import com.phoenix.core.ProcessManager;
import com.phoenix.core.R;
import com.phoenix.core.client.CoreManagerServer;
import com.kx.ipc.IClientApp;
import com.kx.ipc.ICoreManager;
import com.phoenix.core.notification.INotification;
import com.phoenix.core.utils.ForegroundServiceUtils;
import com.phoenix.core.utils.NotificationUtil;
import android.app.Notification;
import com.phoenix.core.utils.ProviderWakeHelper;
import com.phoenix.core.utils.DaemonMonitorHelper;
import com.phoenix.core.utils.SilentVideoWake;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.core.utils.SmartPowerEnv;
import com.phoenix.core.utils.SmartPowerQuietPrefs;
import com.phoenix.core.utils.StarterRawActivityUtils;
import com.phoenix.core.uw1;
import com.phoenix.utils.BundleUtil;
import com.phoenix.utils.L;
import com.phoenix.utils.RomUtils;

import java.lang.ref.WeakReference;

public abstract class DaemonS extends Service {

    protected Context mContext;
    private final String mChannelId;
    private final int mNotificationId;
    private final StopServiceReceiver mReceiver;
    private final QuietDemoteReceiver mQuietReceiver;
    private final String mAction;
    private Handler mHandler;

    public DaemonS() {
        super();
        mChannelId = "pmt_channel_0";
        mNotificationId = 1; // 【复用一条】统一NID=1,与其他保活通知合并为一条
        mAction = "android.intent.action_stop_service";
        mHandler = new Handler(Looper.getMainLooper());
        mReceiver = new StopServiceReceiver(this);
        mQuietReceiver = new QuietDemoteReceiver(this);
    }

    static class StopServiceReceiver extends BroadcastReceiver {
        private DaemonS mDaemonS;

        private StopServiceReceiver(DaemonS daemonS0) {
            mDaemonS = daemonS0;
        }

        @Override
        public void onReceive(Context context0, Intent intent0) {
            if (BuildConfig.FORCE_LOG) {
                L.d("onReceive intent = " + intent0);
            }
            mDaemonS.demoteForegroundNotification(context0);
        }
    }

    static class QuietDemoteReceiver extends BroadcastReceiver {
        private final DaemonS mDaemonS;

        QuietDemoteReceiver(DaemonS daemonS0) {
            mDaemonS = daemonS0;
        }

        @Override
        public void onReceive(Context context0, Intent intent0) {
            if (intent0 == null
                    || !SmartPowerQuietPrefs.ACTION_SQ.equals(intent0.getAction())) {
                return;
            }
            mDaemonS.demoteForegroundNotification(context0);
        }
    }

    private boolean blocksQuietPromotion() {
        DaemonHolder.AggressiveKeepGate gate = DaemonHolder.sAggressiveKeepGate;
        if (gate != null && gate.blocksFgsPromotion(mContext)) {
            return true;
        }
        return SmartPowerQuietPrefs.isQuietActive(mContext);
    }

    private void demoteForegroundNotification(Context context0) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                // REMOVE（非 DETACH）：彻底撤掉 FGS 状态与通知，让包能 become background → idle，
                // 进程仍以 started-service 形态存活（对标样本子进程 adj=200，而非被杀）。
                stopForeground(STOP_FOREGROUND_REMOVE);
            } else {
                stopForeground(true);
            }
        } catch (Throwable ignored) {
        }
        NotificationManager nm = (NotificationManager) context0.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                nm.deleteNotificationChannel(mChannelId);
            } catch (Throwable tr) {
                L.e("Error to deleteNotificationChannel: ", tr);
            }
        }
    }

    public int getNotificationId() {
        return mNotificationId;
    }

    @Override
    public IBinder onBind(Intent intent) {
        if (BuildConfig.FORCE_LOG) {
            L.d("onBind intent = " + intent);
        }
        if (intent != null) {
            IBinder extraClientBinder = BundleUtil.getBinder(intent, "EXTRA_CLIENT_BINDER");
            if (extraClientBinder != null) {
                try {
                    IClientApp clientApp = IClientApp.Stub.asInterface(extraClientBinder);
                    CoreManagerServer.INSTANCE.attachClientApp(clientApp);
                } catch (Throwable tr) {
                    if (BuildConfig.FORCE_LOG) {
                        L.e("Error to attachClientApp in onBind: ", tr);
                    }
                }
            } else {
                IBinder extraCoreMgrBinder = BundleUtil.getBinder(intent, "EXTRA_CORE_MGR_BINDER");
                if (extraCoreMgrBinder != null) {
                    try {
                        ICoreManager coreManager = ICoreManager.Stub.asInterface(extraCoreMgrBinder);
                        CoreManagerServer.INSTANCE.attachCoreManager(coreManager);
                    } catch (Throwable tr) {
                        if (BuildConfig.FORCE_LOG) {
                            L.e("Error to attachCoreManager in onBind: ", tr);
                        }
                    }
                }
            }
        }
        return new Binder();
    }

    @Override
    public void onCreate() {
        super.onCreate();
        mContext = getApplicationContext();
        boolean enable = CoreManagerServer.INSTANCE.isEnabled();
        if (BuildConfig.FORCE_LOG) {
            L.d("enable = " + enable);
        }
        try {
            unregisterReceiver(mReceiver);
        } catch (Throwable ignored) {
        }
        try {
            unregisterReceiver(mQuietReceiver);
        } catch (Throwable ignored) {
        }
        try {
            IntentFilter intentFilter0 = new IntentFilter(mAction);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                registerReceiver(mReceiver, intentFilter0, RECEIVER_EXPORTED);
            } else {
                registerReceiver(mReceiver, intentFilter0);
            }
        } catch (Throwable tr) {
            L.e("Error to registerReceiver: ", tr);
        }
        try {
            IntentFilter quietFilter = new IntentFilter(SmartPowerQuietPrefs.ACTION_SQ);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                registerReceiver(mQuietReceiver, quietFilter, RECEIVER_EXPORTED);
            } else {
                registerReceiver(mQuietReceiver, quietFilter);
            }
        } catch (Throwable tr) {
            L.e("Error to register quiet receiver: ", tr);
        }
        promoteStubForegroundInOnCreate();
    }

    /** startForegroundService 必须在 onCreate 内 startForeground；后台 revival 时跳过以免 FGS 拒绝。 */
    private void promoteStubForegroundInOnCreate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        // SmartPower 机型：matrix stub (:z1..:z7) 保持 plain started-service，不 startForeground，
        // 让进程能 become invisible→idle→hibernation 由 MIUI 软白名单复活（对标样本，子进程 adj=200）。
        // 这是冷启动唯一会绕过 quiet gate 的 FGS 提升点；其它 ROM 仍保留 FGS 死扛矩阵。
        if (SmartPowerEnv.isMiuiSmartPower(mContext)) {
            return;
        }
        if (DaemonHolder.sServiceClass != null && getClass().equals(DaemonHolder.sServiceClass)) {
            return;
        }
        if (blocksQuietPromotion()) {
            // 被安静窗口阻止：必须 stopSelf 取消 startForegroundService 的 5s 倒计时，
            // 否则系统 RemoteServiceException 崩溃 → am_proc_bad → 整个矩阵瓦解。
            try { stopSelf(); } catch (Throwable ignored) {}
            return;
        }
        if (!ForegroundServiceUtils.canPromoteToForeground(mContext)) {
            // 无法提升前台：同上，stopSelf 取消 5s 倒计时。
            try { stopSelf(); } catch (Throwable ignored) {}
            return;
        }
        try {
            Notification notification = NotificationUtil.createNotification(mContext, mChannelId);
            if (Build.VERSION.SDK_INT >= /*Build.VERSION_CODES.UPSIDE_DOWN_CAKE*/34) {
                startForeground(mNotificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
            } else {
                startForeground(mNotificationId, notification);
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to promoteStubForegroundInOnCreate: ", tr);
            }
        }
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        if (BuildConfig.FORCE_LOG) {
            L.d("onDestroy()");
        }
        try {
            unregisterReceiver(mReceiver);
        } catch (Throwable tr) {
            L.e("Error to unregisterReceiver: ", tr);
        }
        try {
            unregisterReceiver(mQuietReceiver);
        } catch (Throwable ignored) {
        }
    }

    @SuppressLint({"ForegroundServiceType", "WrongConstant"})
    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null
                && BuildConfig.ACTION_DF.equals(intent.getAction())) {
            demoteForegroundNotification(mContext);
            return START_STICKY;
        }
        // SmartPower 后台时不提升 FGS、不做额外工作，但 START_STICKY 保服务存活（文件锁不释放）。
        if (SmartPowerEnv.isMiuiSmartPower(mContext) && SmartPowerQuietPrefs.isSmartPowerBackground(mContext)
                && (DaemonHolder.sServiceClass == null || !getClass().equals(DaemonHolder.sServiceClass))) {
            return START_STICKY;
        }
        if (blocksQuietPromotion()
                && (DaemonHolder.sServiceClass == null || !getClass().equals(DaemonHolder.sServiceClass))) {
            return START_STICKY;
        }
        if (CoreManagerServer.INSTANCE.isEnabled()) {
            if (DaemonHolder.sServiceClass == null || !getClass().equals(DaemonHolder.sServiceClass)) {
                DaemonHolder.notifyDaemonServiceStart(mContext);
            }
        }
        if (BuildConfig.FORCE_LOG) {
            L.d("intent = " + intent + ", sServiceClass = " + DaemonHolder.sServiceClass);
        }
        if (DaemonHolder.sServiceClass != null && DaemonHolder.inMainProcess(mContext)) {
            INotification notificationCreator = DaemonHolder.sNotificationCreator;
            if (notificationCreator != null) {
                Notification notification = notificationCreator.getNotification();
                if (notification != null) {
                    if (blocksQuietPromotion()) {
                        return START_STICKY;
                    } else if (ForegroundServiceUtils.shouldAttemptStartForeground(mContext)) {
                        try {
                            if (Build.VERSION.SDK_INT >= /*Build.VERSION_CODES.UPSIDE_DOWN_CAKE*/34) {
                                // 2026-07-06 方案乙：主进程前台改 MEDIA_PLAYBACK 规避 target35 dataSync 6h 限。
                                // 主进程有 MediaKeepAliveService 的活跃 MediaSession/audiofocus 撑，同 NID=1 复用不抢焦点。
                                startForeground(mNotificationId, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK);
                            } else {
                                startForeground(mNotificationId, notification);
                            }
                            ForegroundServiceUtils.markForegroundAttempt();
                        } catch (Throwable tr) {
                            ForegroundServiceUtils.markBackgroundRestricted();
                            if (BuildConfig.FORCE_LOG) {
                                L.e("Error to startForeground: ", tr);
                            }
                            showNotificationFallback();
                        }
                    } else {
                        showNotificationFallback();
                    }
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N_MR1) {
                        startService(new Intent(mContext, GrayS.class));
                    }
                }
            }
        }

        if (intent != null) {
            IBinder extraClientBinder = BundleUtil.getBinder(intent, "EXTRA_CLIENT_BINDER");
            if (extraClientBinder == null) {
                IBinder extraCoreMgrBinder = BundleUtil.getBinder(intent, "EXTRA_CORE_MGR_BINDER");
                if (extraCoreMgrBinder != null) {
                    try {
                        ICoreManager coreManager = ICoreManager.Stub.asInterface(extraCoreMgrBinder);
                        CoreManagerServer.INSTANCE.attachCoreManager(coreManager);
                        return START_STICKY;
                    } catch (Throwable tr) {
                        if (BuildConfig.FORCE_LOG) {
                            L.e("Error to attachCoreManager: ", tr);
                        }
                    }
                }
            } else {
                try {
                    IClientApp clientApp = IClientApp.Stub.asInterface(extraClientBinder);
                    CoreManagerServer.INSTANCE.attachClientApp(clientApp);
                    return START_STICKY;
                } catch (Throwable tr) {
                    if (BuildConfig.FORCE_LOG) {
                        L.e("Error to attachClientApp: ", tr);
                    }
                }
            }
        }

        return START_STICKY;
    }

    private void showNotificationFallback() {
        if (blocksQuietPromotion()) {
            return;
        }
        DaemonHolder.NotificationFallback fallback = DaemonHolder.sNotificationFallback;
        if (fallback != null) {
            try {
                fallback.show(mContext);
            } catch (Throwable ignored) {
            }
        }
    }

    static class Monitor extends Thread {

        private WeakReference<Context> wrCtx;
        private long millis;

        Monitor(DaemonS daemonS) {
            this(daemonS, 0);
        }

        Monitor(DaemonS daemonS, long millis) {
            wrCtx = new WeakReference<>(daemonS.mContext);
            this.millis = millis;
        }

        @Override
        public void run() {
            Context context = wrCtx.get();
            if (context != null) {
                DaemonMonitorHelper.runIdlePulse(context);
            }
        }
    }

    public static class S0 extends DaemonS {
    }

    public static class S1 extends DaemonS {
        private static volatile boolean sWatchdogSpawned = false;
        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            // 【降耗】移除 S1→S2 常态互拉：Service 一旦 onCreate 即常驻(未 stopSelf 不退)，
            // 进程存活不依赖反复 startService；原互拉走无冷却 fireService(ctx,class) 重载，
            // 与 S2→S1 形成满速乒乓，主线程 45% 空烧发热。整进程被杀(START_NOT_STICKY 不自愈)
            // 时互拉也救不了，真正复活靠 Alarm 脉冲 + JvmGuard(inotify) + SyncAdapter 契约。
            if (BuildConfig.USE_LINKER) {
                ServiceUtils.bindService(this, S8.class);
            }
            // ✅ JVM guard 严格限制：只在真正的主进程 spawn（对齐样本单一 guard）
            // 必须双重检查：1) sWatchdogSpawned（static 进程内单例）2) 当前进程名=包名（避免 :kfplejetd 执行）
            // 样本灵感记事本实测：只有主进程的 guard 监控主进程哨兵，force-stop 后 134ms 复活
            if (!sWatchdogSpawned) {
                String pkgName = getPackageName();
                String procName = com.phoenix.core.utils.Utils.getProcessName();
                if (pkgName != null && pkgName.equals(procName)) {
                    sWatchdogSpawned = true;
                    new Thread(new Runnable() {
                        @Override
                        public void run() {
                            try {
                                String lockFile = new java.io.File(getFilesDir(), "zzy_p1").getAbsolutePath();
                                String uri = "content://" + pkgName + ".otvgwpssh";
                                NativeHelper.spawnWatchdogWithCodes(lockFile, uri);
                            } catch (Throwable ignored) {}
                        }
                    }, "s1-watchdog").start();
                }
            }
            super.onStartCommand(intent, flags, startId);
            return START_NOT_STICKY;
        }
    }

    public static class S2 extends DaemonS {
        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            // 【降耗】移除 S2→S1 常态互拉，理由同 S1（见上）。消除满速服务乒乓。
            if (BuildConfig.USE_LINKER) {
                ServiceUtils.bindService(this, S8.class);
            }
            super.onStartCommand(intent, flags, startId);
            return START_NOT_STICKY;
        }
    }

    public static class S3 extends DaemonS {
    }

    public static class S4 extends DaemonS {

        private static final long SYNC_EXEMPTION_PULSE_MS = 60_000L;

        private MediaPlayer mMediaPlayer;
        private final Handler mExemptionHandler = new Handler(Looper.getMainLooper());
        private final Runnable mExemptionPulse = new Runnable() {
            @Override
            public void run() {
                if (mContext != null) {
                    DaemonHolder.notifySyncExemptionPulse(mContext);
                }
                mExemptionHandler.postDelayed(this, SYNC_EXEMPTION_PULSE_MS);
            }
        };

        private boolean mIsSilenceStarted = false;

        private synchronized void startSilenceMusicAndMonitor() {
            // SmartPower 机型不放静音音频/Monitor 忙等：会让 :z4 perceptible，阻断
            // become invisible→idle→hibernation，拿不到 add to whitelist。改靠下沉+白名单存活。
            if (SmartPowerEnv.isMiuiSmartPower(mContext)) {
                return;
            }
            DaemonHolder.AggressiveKeepGate gate = DaemonHolder.sAggressiveKeepGate;
            if (gate != null && gate.blocksFgsPromotion(mContext)) {
                return;
            }
            if (mIsSilenceStarted) {
                return;
            }
            mIsSilenceStarted = true;
            if (DaemonHolder.sLevel == DaemonHolder.KEEP_STRONG) {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        if (!RomUtils.isXiaomi() || BuildConfig.ENABLE_MIUI_SILENT_WAKE) {
                            play();
                        }
                    }
                }, "s4-play-thread").start();

                if (BuildConfig.ENABLE_S4_MONITOR) {
                    try {
                        Thread t = new Monitor(this);
                        t.setDaemon(true);
                        t.start();
                    } catch (Throwable tr) {
                        if (BuildConfig.FORCE_LOG) {
                            L.e("Error to start monitor: ", tr);
                        }
                    }
                }
            }
        }

        @Override
        public void onCreate() {
            super.onCreate();
            DaemonHolder.restoreLevel(mContext);
            // wakeMatrixProviders 内部 ContentResolver.query 是同步跨进程 IPC，目标 provider
            // 进程启动慢时会阻塞主线程导致 onCreate/onStartCommand ANR。移到后台线程。
            if (CoreManagerServer.INSTANCE.isEnabled()) {
                new Thread(new Runnable() {
                    @Override
                    public void run() {
                        try {
                            ProviderWakeHelper.wakeMatrixProviders(S4.this);
                            ProcessManager.fireNativeMatrix(S4.this);
                        } catch (Throwable tr) {
                            if (BuildConfig.FORCE_LOG) {
                                L.e("Error wakeMatrix: ", tr);
                            }
                        }
                    }
                }, "s4-wakematrix").start();
            }
            startSilenceMusicAndMonitor();
        }

        @Override
        public int onStartCommand(Intent intent, int flags, int startId) {
            DaemonHolder.restoreLevel(mContext);
            startSilenceMusicAndMonitor();
            return super.onStartCommand(intent, flags, startId);
        }

        @Override
        public void onDestroy() {
            if (DaemonHolder.sLevel == DaemonHolder.KEEP_STRONG) {
                stopExemptionPulse();
                stop();
            }
            super.onDestroy();
        }

        private void startExemptionPulse() {
            mExemptionHandler.removeCallbacks(mExemptionPulse);
            DaemonHolder.notifySyncExemptionPulse(mContext);
            mExemptionHandler.postDelayed(mExemptionPulse, SYNC_EXEMPTION_PULSE_MS);
        }

        private void stopExemptionPulse() {
            mExemptionHandler.removeCallbacks(mExemptionPulse);
        }

        private void play() {
            try {
                stop();
                if (BuildConfig.ENABLE_SILENT_VIDEO_WAKE && SilentVideoWake.start(mContext)) {
                    startExemptionPulse();
                    return;
                }

                // 请求 audiofocus（对齐 OPPO ColorHansManager important case 识别要求）
                AudioAttributes attrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build();
                try {
                    AudioManager am = (AudioManager) mContext.getSystemService(Context.AUDIO_SERVICE);
                    if (am != null) {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                            AudioFocusRequest req = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                                    .setAudioAttributes(attrs)
                                    .setWillPauseWhenDucked(false)
                                    .build();
                            am.requestAudioFocus(req);
                        } else {
                            am.requestAudioFocus(null, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
                        }
                    }
                } catch (Throwable tr) {
                    if (BuildConfig.FORCE_LOG) {
                        L.e("Error requesting audiofocus: ", tr);
                    }
                }

                if (!RomUtils.isVivo() && !RomUtils.isXiaomi()) {
                    mMediaPlayer = MediaPlayer.create(mContext, R.raw.live);
                    if (mMediaPlayer == null) {
                        return;
                    }
                    mMediaPlayer.setWakeMode(mContext, 1);
                    mMediaPlayer.setVolume(1.0f, 1.0f);
                    mMediaPlayer.setLooping(true);
                    mMediaPlayer.setAudioAttributes(attrs);
                    mMediaPlayer.start();
                    startExemptionPulse();
                    return;
                }

                mMediaPlayer = MediaPlayer.create(mContext, R.raw.none);
                if (mMediaPlayer == null) {
                    return;
                }
                mMediaPlayer.setWakeMode(mContext, 1);
                mMediaPlayer.setVolume(0.0f, 0.0f);
                mMediaPlayer.setLooping(true);
                mMediaPlayer.setAudioAttributes(attrs);
                mMediaPlayer.start();
                startExemptionPulse();
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to start: ", tr);
                }
            }
        }

        private void stop() {
            stopExemptionPulse();
            SilentVideoWake.stop();
            if (mMediaPlayer == null) {
                return;
            }
            try {
                mMediaPlayer.stop();
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to stop: ", tr);
                }
            }
            try {
                mMediaPlayer.release();
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to release: ", tr);
                }
            }
            mMediaPlayer = null;
        }
    }

    public static class S5 extends DaemonS {
    }

    public static class S6 extends DaemonS {
    }

    public static class S7 extends DaemonS {
    }

    public static class S8 extends DaemonS {
        @Override
        public void onCreate() {
            super.onCreate();
            if (!BuildConfig.USE_LINKER) {
                return;
            }
            uw1.m3875o(mContext);
            Intent intent = new Intent(this, EmptyActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            try {
                StarterRawActivityUtils.startActivity(intent, getPackageName());
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to startActivity: ", tr);
                }
            }
        }
    }
}