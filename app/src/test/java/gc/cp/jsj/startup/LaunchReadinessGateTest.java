package gc.cp.jsj.startup;

import gc.cp.jsj.ads.core.AdSdkState;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;

public final class LaunchReadinessGateTest {
    private static final AdSdkState READY = new AdSdkState(AdSdkState.Status.READY, 0, "");
    private static final AdSdkState FAILED = new AdSdkState(AdSdkState.Status.FAILED, 42, "SDK failed");

    @Test public void disabledSdkStillRequiresContentAndRiskButHasNoFiveSecondWait() {
        Scenario s = new Scenario();
        s.sdk.complete(new AdSdkState(AdSdkState.Status.DISABLED, 0, "No app ID"));
        assertEquals(0, s.proceeds.get());
        s.risk.complete(false);
        assertEquals(1, s.proceeds.get());
        assertEquals(0, s.clock.pending());
        assertEquals(0, s.gate.sdkWaitDeadlineMillis());
        assertFalse(s.sdk.join().ready());
    }

    @Test public void queuedDisabledNotificationSkipsWaitWithoutBypassingContent() {
        Clock clock = new Clock(); AtomicInteger proceeds = new AtomicInteger();
        java.util.ArrayDeque<Runnable> uiQueue = new java.util.ArrayDeque<>();
        var sdk = CompletableFuture.completedFuture(new AdSdkState(AdSdkState.Status.DISABLED, 0, ""));
        var gate = new LaunchReadinessGate(5000, clock, uiQueue::add, () -> clock.now,
                6000, proceeds::incrementAndGet, ignored -> {});
        gate.waitForStartup(sdk, CompletableFuture.completedFuture(false));
        assertEquals(0, proceeds.get());
        gate.contentReady();
        assertEquals(1, proceeds.get()); assertEquals(0, clock.pending());
        assertEquals(0, gate.sdkWaitDeadlineMillis());
        while (!uiQueue.isEmpty()) uiQueue.remove().run();
        assertEquals(1, proceeds.get());
    }

    private static final class Clock implements LaunchReadinessGate.Scheduler {
        private static final class Task {
            long due; Runnable action; boolean cancelled, executed;
        }
        long now = 1000;
        final List<Task> tasks = new ArrayList<>();
        @Override public LaunchReadinessGate.Cancellation after(long delay, Runnable action) {
            Task task = new Task(); task.due = now + delay; task.action = action; tasks.add(task);
            return () -> task.cancelled = true;
        }
        void advance(long millis) {
            now += millis;
            for (Task task : new ArrayList<>(tasks)) if (!task.cancelled && !task.executed && task.due <= now) {
                task.executed = true; task.action.run();
            }
        }
        long pending() { return tasks.stream().filter(task -> !task.cancelled && !task.executed).count(); }
    }

    private static final class Scenario {
        final Clock clock = new Clock();
        final AtomicInteger proceeds = new AtomicInteger();
        final List<String> events = new ArrayList<>();
        final CompletableFuture<AdSdkState> sdk = new CompletableFuture<>();
        final CompletableFuture<Boolean> risk = new CompletableFuture<>();
        LaunchReadinessGate gate = create(0);
        LaunchReadinessGate create(long deadline) {
            return new LaunchReadinessGate(5000, clock, Runnable::run, () -> clock.now,
                    deadline, proceeds::incrementAndGet, events::add);
        }
        Scenario() { gate.waitForStartup(sdk, risk); gate.contentReady(); }
    }

    @Test public void sdkSuccessAloneNeverLeavesTheLaunchScreen() {
        Scenario s = new Scenario(); s.sdk.complete(READY); s.clock.advance(20000);
        assertEquals(0, s.proceeds.get()); assertEquals(0, s.clock.pending());
        s.risk.complete(true); assertEquals(1, s.proceeds.get());
    }

    @Test public void fiveSecondsStartWhenRiskFinishesEvenIfSdkHasAlreadyBeenStartingForALongTime() {
        Scenario s = new Scenario(); s.clock.advance(12000);
        assertEquals(0, s.clock.pending()); assertEquals(0, s.proceeds.get());
        s.risk.complete(true); assertEquals(s.clock.now + 5000, s.gate.sdkWaitDeadlineMillis());
        s.clock.advance(4999); assertEquals(0, s.proceeds.get());
        s.clock.advance(1); assertEquals(1, s.proceeds.get()); assertFalse(s.sdk.isDone());
    }

    @Test public void sdkSuccessDuringTheExtraWaitContinuesImmediately() {
        Scenario s = new Scenario(); s.risk.complete(true); s.clock.advance(1500);
        s.sdk.complete(READY); assertEquals(1, s.proceeds.get()); assertEquals(0, s.clock.pending());
        s.clock.advance(10000); assertEquals(1, s.proceeds.get());
    }

    @Test public void sdkFailureStillUsesTheFallbackMeasuredAfterRisk() {
        Scenario s = new Scenario(); s.sdk.complete(FAILED); s.clock.advance(8000);
        assertEquals(0, s.proceeds.get()); assertEquals(0, s.clock.pending());
        s.risk.complete(false); s.clock.advance(4999); assertEquals(0, s.proceeds.get());
        s.clock.advance(1); assertEquals(1, s.proceeds.get()); assertFalse(s.sdk.join().ready());
    }

    @Test public void aFailedRiskDecisionIsStillAResultAndDoesNotBlockHomeForever() {
        Scenario s = new Scenario(); s.sdk.complete(READY); s.risk.complete(false);
        assertEquals(1, s.proceeds.get()); assertTrue(s.events.contains("risk-finished"));
    }

    @Test public void aRiskPipelineExceptionAlsoFinishesTheWaitWithoutPretendingItPassed() {
        Scenario s = new Scenario(); s.risk.completeExceptionally(new IllegalStateException("Config failed"));
        assertTrue(s.events.contains("risk-failed")); s.clock.advance(5000); assertEquals(1, s.proceeds.get());
    }

    @Test public void localContentMustAlsoBeReadyBeforeContinuing() {
        Clock clock = new Clock(); AtomicInteger proceeds = new AtomicInteger();
        LaunchReadinessGate gate = new LaunchReadinessGate(5000, clock, Runnable::run, () -> clock.now,
                0, proceeds::incrementAndGet, ignored -> { });
        gate.waitForStartup(CompletableFuture.completedFuture(READY), CompletableFuture.completedFuture(true));
        assertEquals(0, proceeds.get()); assertEquals(0, clock.pending());
        clock.advance(5000); assertEquals(0, proceeds.get()); assertEquals(0, clock.pending());
        assertEquals(0, gate.sdkWaitDeadlineMillis());
        gate.contentReady(); assertEquals(1, proceeds.get());
    }
    @Test public void completedResultsReleaseContentWithoutWaitingForQueuedNotifications() {
        Clock clock = new Clock(); AtomicInteger proceeds = new AtomicInteger();
        java.util.ArrayDeque<Runnable> uiQueue = new java.util.ArrayDeque<>();
        var sdk = new CompletableFuture<AdSdkState>(); var risk = new CompletableFuture<Boolean>();
        var gate = new LaunchReadinessGate(5000, clock, uiQueue::add, () -> clock.now, 0, proceeds::incrementAndGet, ignored -> {});
        gate.waitForStartup(sdk, risk); sdk.complete(READY); risk.complete(false);
        assertEquals(2, uiQueue.size()); assertEquals(0, proceeds.get());
        gate.contentReady(); assertEquals(1, proceeds.get()); assertEquals(0, clock.pending());
        while (!uiQueue.isEmpty()) uiQueue.remove().run(); assertEquals(1, proceeds.get());
    }
    @Test public void refreshingDoesNotUseAnOldEntryWhoseNotificationIsStillQueued() {
        Clock clock = new Clock(); AtomicInteger proceeds = new AtomicInteger();
        java.util.ArrayDeque<Runnable> uiQueue = new java.util.ArrayDeque<>();
        var sdk = new CompletableFuture<AdSdkState>(); var oldRisk = new CompletableFuture<Boolean>(); var newRisk = new CompletableFuture<Boolean>();
        var gate = new LaunchReadinessGate(5000, clock, uiQueue::add, () -> clock.now, 0, proceeds::incrementAndGet, ignored -> {});
        gate.waitForStartup(sdk, oldRisk); oldRisk.complete(true); sdk.complete(READY);
        gate.waitForStartup(sdk, newRisk); gate.contentReady(); assertEquals(0, proceeds.get());
        newRisk.complete(false); gate.contentReady(); assertEquals(1, proceeds.get());
        while (!uiQueue.isEmpty()) uiQueue.remove().run(); assertEquals(1, proceeds.get());
    }
    @Test public void refreshingFailedSdkPreservesOneFiveSecondFallbackTimer() {
        Clock clock = new Clock(); AtomicInteger proceeds = new AtomicInteger();
        java.util.ArrayDeque<Runnable> uiQueue = new java.util.ArrayDeque<>();
        var sdk = new CompletableFuture<AdSdkState>(); var risk = new CompletableFuture<Boolean>();
        var gate = new LaunchReadinessGate(5000, clock, uiQueue::add, () -> clock.now, 0, proceeds::incrementAndGet, ignored -> {});
        gate.waitForStartup(sdk, risk); sdk.complete(FAILED); risk.complete(true); gate.contentReady();
        assertEquals(0, proceeds.get()); assertEquals(1, clock.pending());
        while (!uiQueue.isEmpty()) uiQueue.remove().run(); assertEquals(1, clock.pending());
        clock.advance(4999); assertEquals(0, proceeds.get()); clock.advance(1); assertEquals(1, proceeds.get());
    }

    @Test public void queuedRiskNotificationDoesNotRestartFiveSecondsWhenTheUiBecomesAvailable() {
        Clock clock = new Clock(); AtomicInteger proceeds = new AtomicInteger();
        java.util.ArrayDeque<Runnable> uiQueue = new java.util.ArrayDeque<>();
        var sdk = new CompletableFuture<AdSdkState>(); var risk = new CompletableFuture<Boolean>();
        var gate = new LaunchReadinessGate(5000, clock, uiQueue::add, () -> clock.now, 0, proceeds::incrementAndGet, ignored -> {});
        gate.waitForStartup(sdk, risk); risk.complete(true);
        clock.advance(3000); gate.contentReady();
        assertEquals(6000, gate.sdkWaitDeadlineMillis());
        while (!uiQueue.isEmpty()) uiQueue.remove().run();
        assertEquals(1, clock.pending());
        clock.advance(1999); assertEquals(0, proceeds.get());
        clock.advance(1); assertEquals(1, proceeds.get());
    }

    @Test public void aNewEntryIgnoresTheOldRiskResult() {
        Scenario s = new Scenario(); CompletableFuture<Boolean> newer = new CompletableFuture<>();
        s.gate.waitForStartup(s.sdk, newer); s.sdk.complete(READY); s.risk.complete(true);
        assertEquals(0, s.proceeds.get()); assertEquals(0, s.clock.pending());
        newer.complete(false); assertEquals(1, s.proceeds.get());
    }

    @Test public void repeatedEntryDoesNotExtendTheFiveSecondDeadline() {
        Scenario s = new Scenario(); s.risk.complete(true); s.clock.advance(3000);
        long deadline = s.gate.sdkWaitDeadlineMillis(); s.gate.waitForStartup(s.sdk, s.risk);
        assertEquals(deadline, s.gate.sdkWaitDeadlineMillis()); s.clock.advance(2000); assertEquals(1, s.proceeds.get());
    }

    @Test public void aNewEntryCancelsTheOldDeadlineUntilTheNewRiskRoundFinishes() {
        Scenario s = new Scenario(); s.risk.complete(true); s.clock.advance(4000);
        CompletableFuture<Boolean> newer = new CompletableFuture<>(); s.gate.waitForStartup(s.sdk, newer);
        s.clock.advance(10000); assertEquals(0, s.proceeds.get());
        newer.complete(true); s.clock.advance(4999); assertEquals(0, s.proceeds.get());
        s.clock.advance(1); assertEquals(1, s.proceeds.get());
    }

    @Test public void activityRecreationPreservesTheOriginalRiskCompletionDeadline() {
        Scenario s = new Scenario(); s.risk.complete(true); s.clock.advance(3000);
        long deadline = s.gate.sdkWaitDeadlineMillis(); s.gate.close();
        s.gate = s.create(deadline); s.gate.waitForStartup(s.sdk, s.risk); s.gate.contentReady();
        s.clock.advance(1999); assertEquals(0, s.proceeds.get());
        s.clock.advance(1); assertEquals(1, s.proceeds.get());
    }

    @Test public void closingCancelsTheWaitAndLateSdkSuccessCannotContinueAgain() {
        Scenario s = new Scenario(); s.risk.complete(true); s.gate.close(); s.clock.advance(10000);
        s.sdk.complete(READY); assertEquals(0, s.proceeds.get()); assertEquals(0, s.clock.pending());
    }

    @Test public void lateSdkSuccessAfterFallbackDoesNotRepeatTheNextLaunchStage() {
        Scenario s = new Scenario(); s.risk.complete(true); s.clock.advance(5000); assertEquals(1, s.proceeds.get());
        s.sdk.complete(READY); assertEquals(1, s.proceeds.get());
    }
}
