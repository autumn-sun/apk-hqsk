package gc.cp.jsj.oaid;

import android.app.Application;
import android.os.Looper;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import java.util.function.Consumer;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public final class HonorOaidClientTest {
    @Before public void honor() { org.robolectric.shadows.ShadowBuild.setBrand("HONOR"); }
    @Test public void duplicateVendorCallbacksCompleteOnceOnBackground() throws Exception {
        AtomicInteger calls = new AtomicInteger(); CompletableFuture<OaidResult> result = new CompletableFuture<>();
        HonorOaidClient client = new HonorOaidClient((context, receive) -> {
            receive.accept(OaidResult.fromIdentifier("oaid")); receive.accept(OaidResult.failure("late"));
        }, 1000);
        try {
            client.fetch(RuntimeEnvironment.getApplication(), value -> {
                assertNotEquals(Looper.getMainLooper(), Looper.myLooper()); calls.incrementAndGet(); result.complete(value);
            });
            assertTrue(result.get(1, TimeUnit.SECONDS).successful); assertEquals(1, calls.get());
        } finally { client.cancel(); }
    }
    @Test public void timeoutCompletesFailureWithoutDispatchingMainAndIgnoresLateSuccess() throws Exception {
        AtomicReference<Consumer<OaidResult>> vendorCallback = new AtomicReference<>(); CountDownLatch entered = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger(); CompletableFuture<OaidResult> result = new CompletableFuture<>();
        HonorOaidClient client = new HonorOaidClient((context, receive) -> { vendorCallback.set(receive); entered.countDown(); }, 200);
        try {
            client.fetch(RuntimeEnvironment.getApplication(), value -> { calls.incrementAndGet(); result.complete(value); });
            assertTrue(entered.await(1, TimeUnit.SECONDS)); assertFalse(result.get(1, TimeUnit.SECONDS).successful);
            assertTrue(result.get().detail.contains("超时")); vendorCallback.get().accept(OaidResult.fromIdentifier("late"));
            assertEquals(1, calls.get());
        } finally { client.cancel(); }
    }
    @Test public void cancellationDropsLateVendorCallback() throws Exception {
        AtomicReference<Consumer<OaidResult>> vendorCallback = new AtomicReference<>(); CountDownLatch entered = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        HonorOaidClient client = new HonorOaidClient((context, receive) -> { vendorCallback.set(receive); entered.countDown(); }, 1000);
        client.fetch(RuntimeEnvironment.getApplication(), ignored -> calls.incrementAndGet());
        assertTrue(entered.await(1, TimeUnit.SECONDS)); client.cancel();
        vendorCallback.get().accept(OaidResult.fromIdentifier("late")); assertEquals(0, calls.get());
    }
    @Test public void vendorExceptionBecomesAnOaidFailureOnBackground() throws Exception {
        CompletableFuture<OaidResult> result = new CompletableFuture<>();
        HonorOaidClient client = new HonorOaidClient((context, receive) -> { throw new IllegalStateException("vendor unavailable"); }, 1000);
        try {
            client.fetch(RuntimeEnvironment.getApplication(), result::complete);
            assertTrue(result.get(1, TimeUnit.SECONDS).detail.contains("vendor unavailable"));
        } finally { client.cancel(); }
    }
}
