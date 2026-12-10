package gc.cp.jsj.logging;

import android.os.SystemClock;
import gc.cp.jsj.BuildConfig;

/** Debug-only stage diagnostics. Keep each timer on its originating thread; measure queues separately. */
public final class OperationTimer {
    private final AppLog.Category category;
    private final String operation;
    private final long started;
    private long previous, previousCpu;

    private OperationTimer(AppLog.Category category, String operation) {
        this.category = category; this.operation = operation;
        started = previous = now(); previousCpu = SystemClock.currentThreadTimeMillis();
        AppLog.d(category, operation + ".start", "thread=" + Thread.currentThread().getName());
    }
    public static OperationTimer start(AppLog.Category category, String operation) { return new OperationTimer(category, operation); }
    public static long now() { return SystemClock.elapsedRealtimeNanos(); }
    public void mark(String phase) {
        if (!BuildConfig.DEBUG) return;
        long end = now(), cpu = SystemClock.currentThreadTimeMillis();
        AppLog.d(category, operation + "." + phase, "stageMs=" + ((end - previous) / 1_000_000d)
                + " stageCpuMs=" + (cpu - previousCpu) + " totalMs=" + ((end - started) / 1_000_000d)
                + " thread=" + Thread.currentThread().getName());
        previous = end; previousCpu = cpu;
    }
    public static void queue(AppLog.Category category, String operation, long queuedAt) {
        if (BuildConfig.DEBUG) AppLog.d(category, operation,
                "queueMs=" + ((now() - queuedAt) / 1_000_000d) + " thread=" + Thread.currentThread().getName());
    }
}
