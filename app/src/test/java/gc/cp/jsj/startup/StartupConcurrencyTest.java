package gc.cp.jsj.startup;

import android.app.Application;
import android.os.Looper;
import gc.cp.jsj.ads.core.*;
import gc.cp.jsj.risk.*;
import gc.cp.jsj.support.TrackingFixture;
import gc.cp.jsj.testing.HonorServiceContext;
import java.util.Collections;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Hold the SDK's synchronous API on UI while real OAID -> HTTP -> risk -> tracking run. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public final class StartupConcurrencyTest {
    @Test public void configRiskAndReportingFinishWhileSdkSynchronousCallStillOccupiesMain() throws Exception {
        runWhileMainIsBlocked(false);
    }
    @Test public void limitedOaidStillRequestsConfigWithEmptyValueWhileSdkOccupiesMain() throws Exception {
        runWhileMainIsBlocked(true);
    }
    private void runWhileMainIsBlocked(boolean limited) throws Exception {
        org.robolectric.shadows.ShadowBuild.setBrand("HONOR");
        org.robolectric.shadows.ShadowBuild.setManufacturer("HONOR");
        ExecutorService network = Executors.newSingleThreadExecutor(), checksWorker = Executors.newSingleThreadExecutor();
        try {
            var fixture = new TrackingFixture(network);
            var context = new HonorServiceContext(RuntimeEnvironment.getApplication());
            context.limited = limited;
            CountDownLatch reported = new CountDownLatch(1);
            AtomicReference<Thread> checkThread = new AtomicReference<>();
            RiskEngine.DeviceChecks checks = new RiskEngine.DeviceChecks() {
                @Override public SimObservation sim() {
                    checkThread.set(Thread.currentThread()); return new SimObservation(SimObservation.Status.PRESENT, "ready");
                }
                @Override public boolean isPackageInstalled(String name) { return false; }
            };
            var risk = new RiskController(fixture.loader, fixture.tracker, new RiskEngine(checks, RiskPolicy.defaults()),
                    fixture.attribution, checksWorker, new RiskDiagnostics() {
                @Override public void onState(RiskState state) {
                    if (state.reporting == RiskState.Reporting.SUCCEEDED) reported.countDown();
                }
            });
            var startup = new StartupCoordinator(context, fixture.device, risk);
            CompletableFuture<RiskDecision> riskResult = startup.start(Collections.singletonMap("channel", "test"), "com.test.source");
            AtomicReference<AdSdkClient.Callback> sdkCallback = new AtomicReference<>();
            Thread ui = Thread.currentThread();
            var sdk = new AdSdkStartup(callback -> {
                assertEquals(Looper.getMainLooper(), Looper.myLooper()); sdkCallback.set(callback);
                // Deliberately don't idle main. Old HonorImpl + client-main delivery times out here.
                try {
                    assertTrue(riskResult.get(2, TimeUnit.SECONDS).passed);
                    assertTrue(reported.await(1, TimeUnit.SECONDS));
                    assertEquals(limited ? "" : "test-oaid", fixture.configRequests.get(0).getString("oaId"));
                    assertEquals("6007", fixture.configRequests.get(0).getString("appId"));
                    assertEquals(limited ? "" : "test-oaid", fixture.events.get(0).getJSONObject(0).getString("oaid"));
                    assertEquals(!limited, fixture.device.oaidResult().get().successful);
                    assertEquals(Boolean.TRUE, risk.result.passed);
                    assertNotSame(ui, checkThread.get());
                } catch (Exception error) { throw new AssertionError("Business pipeline was blocked by SDK/UI", error); }
            }, ignored -> {});
            CompletableFuture<AdSdkState> sdkResult = sdk.start();
            assertTrue(riskResult.isDone()); assertFalse(sdkResult.isDone());
            sdkCallback.get().success(); assertTrue(sdkResult.get().ready());
            assertEquals(1, context.modernBindings); assertEquals(0, context.legacyBindings);
        } finally {
            network.shutdownNow(); checksWorker.shutdownNow();
        }
    }
}
