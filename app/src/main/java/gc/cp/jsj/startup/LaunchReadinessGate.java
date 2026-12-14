package gc.cp.jsj.startup;

import gc.cp.jsj.ads.core.AdSdkState;
import java.lang.ref.WeakReference;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.LongSupplier;

/** Wait for a risk result, then allow at most five more seconds for the SDK. */
public final class LaunchReadinessGate implements AutoCloseable {
    public interface Cancellation { void cancel(); }
    public interface Scheduler { Cancellation after(long delayMillis, Runnable action); }

    private final long sdkWaitMillis;
    private final Scheduler scheduler;
    private final Executor ui;
    private final LongSupplier clock;
    private final Runnable continueLaunch;
    private final Consumer<String> diagnostics;
    private CompletableFuture<?> activeRisk;
    private CompletableFuture<AdSdkState> activeSdk;
    private AtomicLong riskCompletedAt;
    private Cancellation timeout;
    private long generation, sdkWaitDeadlineMillis;
    private boolean observingSdk, contentReady, riskReady, sdkReady, sdkDisabled, sdkWaitExpired, proceeded, closed;

    public LaunchReadinessGate(long sdkWaitMillis, Scheduler scheduler, Executor ui, LongSupplier clock,
                               long restoredDeadlineMillis, Runnable continueLaunch, Consumer<String> diagnostics) {
        this.sdkWaitMillis = sdkWaitMillis; this.scheduler = scheduler; this.ui = ui; this.clock = clock;
        this.sdkWaitDeadlineMillis = restoredDeadlineMillis;
        this.continueLaunch = continueLaunch; this.diagnostics = diagnostics;
    }

    /** SDK startup runs independently. The wait timer starts only when this risk future finishes. */
    public void waitForStartup(CompletableFuture<AdSdkState> sdk, CompletableFuture<?> risk) {
        if (closed || proceeded) return;
        WeakReference<LaunchReadinessGate> reference = new WeakReference<>(this);
        Executor executor = ui;
        LongSupplier ticker = clock;
        if (!observingSdk) {
            observingSdk = true;
            activeSdk = sdk;
            sdk.whenComplete((state, error) -> {
                long completedAt = ticker.getAsLong();
                executor.execute(() -> {
                    LaunchReadinessGate gate = reference.get();
                    if (gate != null && !gate.closed && !gate.proceeded) {
                        gate.diagnostics.accept("sdk-callback queueMs=" + Math.max(0, gate.clock.getAsLong() - completedAt));
                        gate.sdkCompleted(state, error);
                    }
                });
            });
        }
        if (activeRisk == risk) return;
        // A genuinely new entry supersedes the old result and its SDK wait deadline.
        if (activeRisk != null) sdkWaitDeadlineMillis = 0;
        activeRisk = risk; riskReady = false; sdkWaitExpired = false; cancelTimeout();
        AtomicLong completionTime = new AtomicLong(-1);
        riskCompletedAt = completionTime;
        long round = ++generation;
        risk.whenComplete((decision, error) -> {
            long completedAt = ticker.getAsLong();
            completionTime.compareAndSet(-1, completedAt);
            executor.execute(() -> {
                LaunchReadinessGate gate = reference.get();
                if (gate != null && !gate.closed && !gate.proceeded && round == gate.generation) {
                    gate.diagnostics.accept("risk-callback queueMs=" + Math.max(0, gate.clock.getAsLong() - completedAt));
                    gate.riskCompleted(round, error, completionTime.get());
                }
            });
        });
    }

    private void sdkCompleted(AdSdkState state, Throwable error) {
        if (closed || proceeded || sdkReady || sdkDisabled) return;
        if (error == null && state != null && state.status() == AdSdkState.Status.DISABLED) {
            sdkDisabled = true; sdkWaitDeadlineMillis = 0; cancelTimeout(); diagnostics.accept("sdk-disabled"); proceedIfReady(); return;
        }
        if (error != null || state == null || !state.ready()) {
            diagnostics.accept("sdk-failed-use-fallback-after-risk"); return;
        }
        sdkReady = true; cancelTimeout(); diagnostics.accept("sdk-ready"); proceedIfReady();
    }

    private void riskCompleted(long round, Throwable error, long completedAt) {
        if (closed || proceeded || round != generation || riskReady) return;
        riskReady = true;
        diagnostics.accept(error == null ? "risk-finished" : "risk-failed");
        if (!sdkReady && !sdkDisabled) {
            if (sdkWaitDeadlineMillis == 0) sdkWaitDeadlineMillis = completedAt + sdkWaitMillis;
            long delay = Math.max(0, sdkWaitDeadlineMillis - clock.getAsLong());
            diagnostics.accept("wait-sdk-after-risk remainingMs=" + delay);
            timeout = scheduler.after(delay, () -> {
                if (closed || proceeded || round != generation || sdkReady || sdkDisabled) return;
                sdkWaitExpired = true; timeout = null;
                diagnostics.accept("sdk-wait-timeout-after-risk"); proceedIfReady();
            });
        }
        proceedIfReady();
    }

    public void contentReady() {
        if (closed) return;
        contentReady = true; diagnostics.accept("content-ready"); proceedIfReady();
    }

    /** A completion notification may still be queued behind a frame; getNow never waits for work. */
    private void refreshCompletedResults() {
        if (!sdkReady && !sdkDisabled && activeSdk != null && activeSdk.isDone()) {
            try {
                AdSdkState state = activeSdk.getNow(null);
                if (state != null && state.ready()) {
                    sdkReady = true; cancelTimeout(); diagnostics.accept("sdk-ready-from-completed-result");
                } else if (state != null && state.status() == AdSdkState.Status.DISABLED) {
                    sdkDisabled = true; sdkWaitDeadlineMillis = 0; cancelTimeout(); diagnostics.accept("sdk-disabled-from-completed-result");
                }
            } catch (CompletionException | CancellationException ignored) { /* SDK failure still uses the timed fallback. */ }
        }
        if (!riskReady && activeRisk != null && activeRisk.isDone()) {
            Throwable error = null;
            try { activeRisk.getNow(null); } catch (CompletionException | CancellationException failure) { error = failure; }
            riskCompletedAt.compareAndSet(-1, clock.getAsLong());
            riskCompleted(generation, error, riskCompletedAt.get());
        }
    }

    private void proceedIfReady() {
        if (closed || proceeded) return;
        refreshCompletedResults();
        if (closed || proceeded) return;
        if (!contentReady || !riskReady || (!sdkReady && !sdkDisabled && !sdkWaitExpired)) {
            diagnostics.accept("startup-waiting contentReady=" + contentReady + " riskReady=" + riskReady
                    + " sdkReady=" + sdkReady + " sdkDisabled=" + sdkDisabled + " sdkWaitExpired=" + sdkWaitExpired);
            return;
        }
        proceeded = true; cancelTimeout(); diagnostics.accept("startup-ready"); continueLaunch.run();
    }

    /** Persist across activity recreation so rotating the screen does not restart the five seconds. */
    public long sdkWaitDeadlineMillis() { return sdkWaitDeadlineMillis; }

    private void cancelTimeout() { if (timeout != null) { timeout.cancel(); timeout = null; } }
    @Override public void close() { closed = true; cancelTimeout(); }
}
