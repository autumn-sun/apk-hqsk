package com.phoenix.core.utils;

import android.content.Context;
import android.os.Process;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;

import java.util.concurrent.atomic.AtomicBoolean;

/** 优化后的 Monitor：低频后台 pulse，禁止 S4 原 busy-loop。 */
public final class DaemonMonitorHelper {

    private static final long S4_IDLE_PULSE_MS = 60_000L;
    private static final long JOB_IMPORTANCE_DELAY_MS = 5_000L;

    private static final AtomicBoolean S4_PULSE_RUNNING = new AtomicBoolean(false);
    private static final AtomicBoolean JOB_CHECK_RUNNING = new AtomicBoolean(false);

    private DaemonMonitorHelper() {
    }

    /** S4 替代样本 busy-loop Monitor：sleep 后走 sIdleHeartbeat。 */
    public static void runIdlePulse(Context context) {
        if (context == null || !BuildConfig.ENABLE_S4_MONITOR) {
            return;
        }
        if (!S4_PULSE_RUNNING.compareAndSet(false, true)) {
            return;
        }
        Context app = context.getApplicationContext();
        Thread t = new Thread(() -> {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                Thread.sleep(S4_IDLE_PULSE_MS);
                if (DaemonHolder.sIdleHeartbeat != null) {
                    DaemonHolder.sIdleHeartbeat.onIdleHeartbeat(app);
                }
            } catch (Throwable ignored) {
            } finally {
                S4_PULSE_RUNNING.set(false);
            }
        }, "s4-idle-pulse");
        t.setDaemon(true);
        t.start();
    }

    /** LJob 替代高优先级 Monitor 线程：延迟检查进程 importance。 */
    public static void runProcessImportanceCheck(Context context) {
        if (context == null) {
            return;
        }
        if (!JOB_CHECK_RUNNING.compareAndSet(false, true)) {
            return;
        }
        Context app = context.getApplicationContext();
        Thread t = new Thread(() -> {
            try {
                Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND);
                Thread.sleep(JOB_IMPORTANCE_DELAY_MS);
                Utils.startInsInfoPossible(app);
            } catch (Throwable ignored) {
            } finally {
                JOB_CHECK_RUNNING.set(false);
            }
        }, "job-importance-check");
        t.setDaemon(true);
        t.start();
    }
}
