package gc.cp.jsj.ads.core;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.Test;
import static org.junit.Assert.*;

public final class AdSdkStartupTest {
    @Test public void disabledSdkNeverInvokesVendorAndNeverPretendsReady() {
        Client client = new Client();
        AdSdkStartup startup = new AdSdkStartup(client, state -> {}, false);
        assertEquals(AdSdkState.Status.DISABLED, startup.completion().join().status());
        assertEquals(AdSdkState.Status.DISABLED, startup.start().join().status());
        assertEquals(AdSdkState.Status.DISABLED, startup.start().join().status());
        assertEquals(0, client.calls);
        assertFalse(startup.isReady());
    }

    private static final class Client implements AdSdkClient {
        int calls;
        Callback callback;
        @Override public void start(Callback value) { calls++; callback = value; }
    }

    @Test public void constructionDoesNotStartSdkBeforeEntryConsentGate() {
        Client client = new Client();
        AdSdkStartup startup = new AdSdkStartup(client, state -> {});
        assertEquals(0, client.calls);
        assertEquals(AdSdkState.Status.NOT_STARTED, startup.state().status());
        assertFalse(startup.isReady());
    }

    @Test public void repeatedEntriesShareOneStartupAndTerminalResult() {
        Client client = new Client(); List<AdSdkState> changes = new ArrayList<>();
        AdSdkStartup startup = new AdSdkStartup(client, changes::add);
        CompletableFuture<AdSdkState> first = startup.start(), second = startup.start();
        assertEquals(1, client.calls); assertFalse(first.isDone());
        assertEquals(AdSdkState.Status.STARTING, startup.state().status());
        client.callback.success();
        assertTrue(startup.isReady()); assertEquals(first.join(), second.join());
        assertEquals(first.join(), startup.start().join()); assertEquals(1, client.calls);
        assertEquals(List.of(AdSdkState.Status.STARTING, AdSdkState.Status.READY),
                changes.stream().map(AdSdkState::status).toList());
    }

    @Test public void completionCanBeObservedBeforeStartupWithoutStartingOrChangingSdkState() {
        Client client = new Client(); AdSdkStartup startup = new AdSdkStartup(client, state -> {});
        var forged = startup.completion(); forged.complete(new AdSdkState(AdSdkState.Status.READY, 0, ""));
        var actual = startup.completion();
        assertEquals(0, client.calls); assertEquals(AdSdkState.Status.NOT_STARTED, startup.state().status());
        assertFalse(actual.isDone()); startup.start(); client.callback.success(); assertTrue(actual.join().ready());
    }

    @Test public void failurePreservesVendorReasonAndNeverPretendsReady() {
        Client client = new Client(); AdSdkStartup startup = new AdSdkStartup(client, state -> {});
        var result = startup.start(); client.callback.fail(4202, "network unavailable");
        assertEquals(AdSdkState.Status.FAILED, result.join().status());
        assertEquals(4202, result.join().errorCode()); assertEquals("network unavailable", result.join().message());
        assertFalse(startup.isReady()); startup.start(); assertEquals(1, client.calls);
    }

    @Test public void duplicateAndContradictoryCallbacksCannotChangeTerminalState() {
        Client client = new Client(); List<AdSdkState> changes = new ArrayList<>();
        AdSdkStartup startup = new AdSdkStartup(client, changes::add);
        var result = startup.start(); client.callback.success(); client.callback.fail(1, "late"); client.callback.success();
        assertTrue(result.join().ready()); assertTrue(startup.isReady()); assertEquals(2, changes.size());
    }

    @Test public void cancellingOrCompletingCallerFutureCannotChangeProcessState() {
        Client client = new Client(); AdSdkStartup startup = new AdSdkStartup(client, state -> {});
        var cancelled = startup.start(); cancelled.cancel(false);
        var forged = startup.start(); forged.complete(new AdSdkState(AdSdkState.Status.READY, 0, ""));
        var observer = startup.start(); assertFalse(startup.isReady()); assertFalse(observer.isDone());
        client.callback.fail(7, null);
        assertEquals(7, observer.join().errorCode()); assertEquals("", observer.join().message());
        assertFalse(startup.isReady()); assertEquals(1, client.calls);
    }

    @Test public void synchronousVendorExceptionBecomesFailure() {
        AdSdkStartup startup = new AdSdkStartup(callback -> { throw new IllegalStateException("bad config"); }, state -> {});
        assertEquals(AdSdkState.Status.FAILED, startup.start().join().status());
        assertTrue(startup.state().message().contains("bad config")); assertFalse(startup.isReady());
    }

    @Test public void missingVendorClassBecomesFailureRatherThanCrashingLaunch() {
        AdSdkStartup startup = new AdSdkStartup(callback -> { throw new NoClassDefFoundError("adapter"); }, state -> {});
        assertEquals(AdSdkState.Status.FAILED, startup.start().join().status());
        assertTrue(startup.state().message().contains("adapter"));
    }
}
