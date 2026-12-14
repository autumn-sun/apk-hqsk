package com.phoenix.core.utils;

import android.app.ActivityManager;
import android.content.Context;
import android.os.SystemClock;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/** 避免 MIUI 后台限制下反复 startForeground 刷屏。 */
public final class ForegroundServiceUtils {

    private static final AtomicLong LAST_FG_ATTEMPT_MS = new AtomicLong(0);
    private static final AtomicLong BG_RESTRICTED_UNTIL_MS = new AtomicLong(0);
    private static final long FG_ATTEMPT_COOLDOWN_MS = 30000L;
    private static final long BG_RESTRICTED_HOLD_MS = 120000L;

    private ForegroundServiceUtils() {
    }

    public static boolean canPromoteToForeground(Context context) {
        if (context == null) {
            return false;
        }
        if (SystemClock.elapsedRealtime() < BG_RESTRICTED_UNTIL_MS.get()) {
            return false;
        }
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) {
            return false;
        }
        List<ActivityManager.RunningAppProcessInfo> procs = am.getRunningAppProcesses();
        if (procs == null) {
            return false;
        }
        String mainProc = context.getPackageName();
        for (ActivityManager.RunningAppProcessInfo info : procs) {
            if (mainProc.equals(info.processName)) {
                return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND;
            }
        }
        return false;
    }

    public static boolean shouldAttemptStartForeground(Context context) {
        if (!canPromoteToForeground(context)) {
            return false;
        }
        long now = SystemClock.elapsedRealtime();
        return now - LAST_FG_ATTEMPT_MS.get() >= FG_ATTEMPT_COOLDOWN_MS;
    }

    public static void markForegroundAttempt() {
        LAST_FG_ATTEMPT_MS.set(SystemClock.elapsedRealtime());
    }

    public static void markBackgroundRestricted() {
        BG_RESTRICTED_UNTIL_MS.set(SystemClock.elapsedRealtime() + BG_RESTRICTED_HOLD_MS);
    }

    public static boolean requireForegroundForStart(Context context) {
        return canPromoteToForeground(context);
    }
}
