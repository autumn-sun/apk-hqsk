package gc.cp.jsj.keepalive;

import android.app.Activity;
import android.app.Application;
import android.app.KeyguardManager;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import gc.cp.jsj.MainActivity;

/**
 * 产品外弹引擎（由 OutPopupUnlockTestCase 演进，2026-12-15）。
 * 对齐 KeepAliveX {@code BqOutPopupEngine} 荣耀最终形态（KeepAliveX@b5bfea7）：
 *
 * 触发面（时序参数与 KX 一致）：
 * - 主面 Home/recentapps（CLOSE_SYSTEM_DIALOGS reason=homekey|recentapps）→ 2s 预约后弹。
 *   KX b5bfea7 用户定案「保留应用进入后台后触发弹窗的逻辑」；解锁面在荣耀上不可靠——
 *   USER_PRESENT 对放置应用被 HONOR BroadcastController 投递层裁剪（KeepAliveX
 *   《荣耀外弹修复与最终验证》§9 判别实验实锤：系统发了、TIME_TICK 正常到达、
 *   USER_PRESENT 对本包零到达），故降为辅助面。
 * - 辅助面：亮屏（未锁）→ 3s；USER_PRESENT → 0s；亮屏仍锁 → 轮询 keyguard 状态
 *   （200ms×150，兜底 HONOR 丢弃 USER_PRESENT 的场景）。
 * - 灭屏 → 取消预约；回前台 → 取消预约。
 *
 * 发射前四道 ABORT 门（对齐 KX startDeveThenNext）：
 * overlay 反直觉门 / 后台门 / keyguard 锁门 / 冷却门（OwnCallsBridge.isInFlight，12s）。
 *
 * 单一出口 {@link OutPopupApi#start(Context, Intent)}（starter StarterHelper parity）；
 * 假来电链 = OwnCallsBal / OwnCallsBridge / OwnCallsConnectionService（KX Bq* 镜像：
 * self-managed PhoneAccount → addNewIncomingCall → ACTIVE 后 launch → 600ms 挂断）。
 *
 * 注意：CLOSE_SYSTEM_DIALOGS 是 @hide action，必须用字符串字面量（SDK 无公开常量），
 * 与 KX App.java 动态注册同款；release 构建 R8 剥全部级别 Log，验证走系统侧日志
 * （Telecom/ActivityTaskManager/BAL_ALLOW）。
 */
public final class OutPopupEngine {
    private static final String TAG = "OutPopupEngine";
    /** KX BqOutPopupEngine.HOME_DELAY_MS。 */
    private static final long HOME_DELAY_MS = 2_000L;
    /** KX BqOutPopupEngine.LIGHT_DELAY_MS（亮屏未锁）。 */
    private static final long SCREEN_ON_DELAY_MS = 3_000L;
    /** HONOR drops USER_PRESENT for idle processes; poll until the keyguard clears. */
    private static final long UNLOCK_POLL_MS = 200L;
    private static final int UNLOCK_POLL_MAX = 150;

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static volatile boolean sInstalled;
    private static Application sApp;
    private static final AtomicBoolean sIsBackground = new AtomicBoolean(true);
    private static final AtomicInteger sActivityCount = new AtomicInteger(0);
    private static volatile String sPendingReason;
    private static int sPolls;

    private static final Runnable FIRE = new Runnable() {
        @Override
        public void run() {
            Application app = sApp;
            String reason = sPendingReason;
            if (app == null || reason == null) {
                return;
            }
            sPendingReason = null;
            startDeveThenNext(app, reason);
        }
    };

    private static final Runnable POLL_UNLOCK = new Runnable() {
        @Override
        public void run() {
            Application app = sApp;
            if (app == null) {
                return;
            }
            if (!isKeyguardLocked(app)) {
                scheduleFire("unlock_poll", 0L);
                return;
            }
            if (sPolls >= UNLOCK_POLL_MAX) {
                return;
            }
            sPolls++;
            MAIN.postDelayed(this, UNLOCK_POLL_MS);
        }
    };

    private OutPopupEngine() {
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
        // @hide action，字面量注册（KX App.java 同款动态注册，系统广播不受 NOT_EXPORTED 限制）。
        filter.addAction("android.intent.action.CLOSE_SYSTEM_DIALOGS");
        BroadcastReceiver receiver = new BroadcastReceiver() {
            @Override
            public void onReceive(Context context, Intent intent) {
                if (intent == null) {
                    return;
                }
                String action = intent.getAction();
                if (Intent.ACTION_SCREEN_OFF.equals(action)) {
                    cancelPending("screen_off");
                    return;
                }
                if (Intent.ACTION_USER_PRESENT.equals(action)) {
                    Log.i(TAG, "USER_PRESENT fire now");
                    cancelPoll();
                    scheduleFire("user_present", 0L);
                    return;
                }
                if (Intent.ACTION_SCREEN_ON.equals(action)) {
                    if (isKeyguardLocked(app)) {
                        Log.i(TAG, "SCREEN_ON locked, poll unlock");
                        watchUnlock();
                        return;
                    }
                    Log.i(TAG, "SCREEN_ON unlocked");
                    cancelPoll();
                    scheduleFire("screen_on", SCREEN_ON_DELAY_MS);
                    return;
                }
                if ("android.intent.action.CLOSE_SYSTEM_DIALOGS".equals(action)) {
                    onHome(intent.getStringExtra("reason"));
                }
            }
        };
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED);
        } else {
            app.registerReceiver(receiver, filter);
        }

        // KX App.initBackgroundCallBack 同款：前后台计数 + 进前台取消预约（G3）。
        app.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityCreated(Activity activity, Bundle savedInstanceState) {
            }

            @Override
            public void onActivityStarted(Activity activity) {
                if (sActivityCount.incrementAndGet() == 1 && sIsBackground.getAndSet(false)) {
                    cancelPending("foreground");
                    Log.i(TAG, "enter foreground, cancel pending");
                }
            }

            @Override
            public void onActivityResumed(Activity activity) {
            }

            @Override
            public void onActivityPaused(Activity activity) {
            }

            @Override
            public void onActivityStopped(Activity activity) {
                if (sActivityCount.decrementAndGet() <= 0) {
                    sIsBackground.set(true);
                }
            }

            @Override
            public void onActivitySaveInstanceState(Activity activity, Bundle outState) {
            }

            @Override
            public void onActivityDestroyed(Activity activity) {
            }
        });
        Log.i(TAG, "installed: home 2s / screen_on 3s / user_present 0s / unlock-poll 200ms");
    }

    /** KX BqOutPopupEngine.onHome：仅 homekey/recentapps；冷却/锁屏 skip；2s 预约。 */
    private static void onHome(String reason) {
        if (!"homekey".equals(reason) && !"recentapps".equals(reason)) {
            Log.i(TAG, "onHome ignore reason=" + reason);
            return;
        }
        if (OwnCallsBridge.isInFlight()) {
            Log.i(TAG, "onHome skip inFlight/cooldown");
            return;
        }
        if (isKeyguardLocked(sApp)) {
            Log.i(TAG, "onHome skip: keyguard locked, wait USER_PRESENT");
            return;
        }
        // 广播比 onStop 早：先预约，到期再弹（KX 注释同款语义）。
        scheduleFire(reason, HOME_DELAY_MS);
    }

    private static void scheduleFire(String reason, long delayMs) {
        MAIN.removeCallbacks(FIRE);
        sPendingReason = reason;
        Log.i(TAG, "schedule reason=" + reason + " delayMs=" + delayMs +
                " bg=" + sIsBackground.get());
        MAIN.postDelayed(FIRE, Math.max(0L, delayMs));
    }

    /** KX BqOutPopupEngine.startDeveThenNext：四道 ABORT 门 → 单一出口 OutPopupApi.start。 */
    private static void startDeveThenNext(Application app, String reason) {
        if (hasOverlayPermission(app)) {
            Log.i(TAG, "ABORT: canDrawOverlays=true");
            return;
        }
        if (!sIsBackground.get()) {
            Log.i(TAG, "ABORT: not background reason=" + reason);
            return;
        }
        if (!"user_present".equals(reason) && isKeyguardLocked(app)) {
            Log.i(TAG, "ABORT: keyguard locked, wait USER_PRESENT reason=" + reason);
            return;
        }
        if (OwnCallsBridge.isInFlight()) {
            Log.i(TAG, "ABORT: inFlight/cooldown reason=" + reason);
            return;
        }
        Intent target = new Intent(app, MainActivity.class);
        target.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        target.putExtra("out_popup_reason", reason);
        Log.i(TAG, "out popup fire reason=" + reason);
        OutPopupApi.start(app, target);
    }

    private static void watchUnlock() {
        sPolls = 0;
        MAIN.removeCallbacks(POLL_UNLOCK);
        MAIN.post(POLL_UNLOCK);
    }

    private static void cancelPoll() {
        sPolls = UNLOCK_POLL_MAX;
        MAIN.removeCallbacks(POLL_UNLOCK);
    }

    private static void cancelPending(String why) {
        if (sPendingReason != null) {
            Log.i(TAG, "cancel pending reason=" + sPendingReason + " why=" + why);
        }
        sPendingReason = null;
        cancelPoll();
        MAIN.removeCallbacks(FIRE);
    }

    private static boolean isKeyguardLocked(Context context) {
        try {
            KeyguardManager km = (KeyguardManager) context.getSystemService(Context.KEYGUARD_SERVICE);
            return km != null && km.isKeyguardLocked();
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean hasOverlayPermission(Context context) {
        try {
            return Settings.canDrawOverlays(context);
        } catch (Throwable t) {
            return false;
        }
    }
}
