package gc.cp.jsj.startup;

import android.app.AlertDialog;
import android.content.Intent;
import android.net.Uri;
import android.os.Looper;
import android.widget.ImageView;
import gc.cp.jsj.*;
import gc.cp.jsj.ads.core.AdSdkClient;
import gc.cp.jsj.ads.core.AdSdkState;
import gc.cp.jsj.ads.gromore.GromoreSdkClient;
import gc.cp.jsj.feature.recipe.common.widget.RecipeImageLoader;
import gc.cp.jsj.risk.RiskDecision;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

/** Real consent/Scheme Activity wiring; replace only network/vendor boundaries. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = JsjApplication.class, shadows = {
        MainStartupTest.SdkClientShadow.class, MainStartupTest.RiskStartupShadow.class,
        MainStartupTest.ImagesShadow.class, MainStartupTest.SplashShadow.class})
public final class MainStartupTest {
    @Implements(value = GromoreSdkClient.class, isInAndroidSdk = false)
    public static class SdkClientShadow {
        static int calls;
        static AdSdkClient.Callback callback;
        static Runnable onStart;
        @Implementation protected void start(AdSdkClient.Callback value) {
            calls++; callback = value; if (onStart != null) onStart.run();
        }
    }
    @Implements(value = StartupCoordinator.class, isInAndroidSdk = false)
    public static class RiskStartupShadow {
        static int calls;
        static Map<String, String> entry;
        static CompletableFuture<RiskDecision> result;
        @Implementation protected CompletableFuture<RiskDecision> start(Map<String, String> value, String source) {
            calls++; entry = value; return result;
        }
    }
    @Implements(value = RecipeImageLoader.class, isInAndroidSdk = false)
    public static class ImagesShadow {
        @Implementation protected void bind(ImageView image, String path, int size) {}
    }
    @Implements(value = gc.cp.jsj.ads.splash.LaunchSplashController.class, isInAndroidSdk = false)
    public static class SplashShadow {
        static int starts;
        static String codeId;
        static java.util.function.Consumer<String> complete;
        @Implementation protected void __constructor__(android.app.Activity activity, android.widget.FrameLayout parent,
                String id, boolean resumed, java.util.function.Consumer<String> completion,
                gc.cp.jsj.ads.tracking.AdTrackingContext tracking) {
            codeId = id; complete = completion;
        }
        @Implementation protected void start() { starts++; }
        @Implementation protected void close() {}
        @Implementation protected void resume() {}
        @Implementation protected void pause() {}
        @Implementation protected void focusChanged(boolean focused) {}
    }
    private ActivityController<MainActivity> controller;
    @Before public void reset() {
        SplashShadow.starts = 0; SplashShadow.codeId = null; SplashShadow.complete = null;
        SdkClientShadow.calls = 0; SdkClientShadow.callback = null;
        SdkClientShadow.onStart = null;
        RiskStartupShadow.calls = 0; RiskStartupShadow.entry = null;
        RiskStartupShadow.result = new CompletableFuture<>();
        RuntimeEnvironment.getApplication().getSharedPreferences("MainActivity", 0).edit().clear().commit();
    }
    @After public void close() throws Exception {
        if (controller != null) controller.pause().stop().destroy();
        gc.cp.jsj.testing.RecipeStorageIdle.await();
    }
    private MainActivity open(String link) {
        MainActivity activity = openBeforeFrame(link); drawLaunchFrame(); return activity;
    }
    private void drawLaunchFrame() {
        android.view.View root = controller.get().findViewById(R.id.app_screen);
        root.getViewTreeObserver().dispatchOnPreDraw(); root.getViewTreeObserver().dispatchOnDraw();
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            java.util.ArrayList<Runnable> callbacks = ReflectionHelpers.callInstanceMethod(root.getViewTreeObserver(), "captureFrameCommitCallbacks");
            if (callbacks != null) for (Runnable callback : callbacks) callback.run();
        }
        shadowOf(Looper.getMainLooper()).idle();
    }
    private MainActivity openBeforeFrame(String link) {
        Intent intent = link == null ? new Intent(Intent.ACTION_MAIN)
                : new Intent(Intent.ACTION_VIEW, Uri.parse(link));
        controller = Robolectric.buildActivity(MainActivity.class, intent);
        controller.setup(); return controller.get();
    }
    private AppServices services() { return ((JsjApplication) RuntimeEnvironment.getApplication()).services(); }

    @Test public void neitherPipelineBlocksTheFirstLaunchFrameEvenForChannelEntry() {
        openBeforeFrame("gc.cp.jsj://open?channel=test");
        assertEquals(0, SdkClientShadow.calls); assertEquals(0, RiskStartupShadow.calls);
        assertNull(ReflectionHelpers.getField(controller.get(), "content"));
        drawLaunchFrame(); assertEquals(1, SdkClientShadow.calls); assertEquals(1, RiskStartupShadow.calls);
    }
    @Test public void aNewLinkBeforeTheFirstFrameUsesItsLatestParametersOnlyOnce() {
        openBeforeFrame("gc.cp.jsj://open?channel=first");
        controller.newIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("gc.cp.jsj://open?channel=latest")));
        assertEquals(0, RiskStartupShadow.calls); drawLaunchFrame();
        assertEquals(1, SdkClientShadow.calls); assertEquals(1, RiskStartupShadow.calls);
        assertEquals("latest", RiskStartupShadow.entry.get("channel"));
    }
    @Test public void removingChannelBeforeTheFirstFrameRestoresThePrivacyGate() {
        openBeforeFrame("gc.cp.jsj://open?channel=first");
        controller.newIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("gc.cp.jsj://open?media=test"))); drawLaunchFrame();
        assertEquals(0, SdkClientShadow.calls); assertEquals(0, RiskStartupShadow.calls);
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }
    @Test public void closingBeforeTheFirstFrameDoesNotStartEitherPipeline() {
        openBeforeFrame("gc.cp.jsj://open?channel=test");
        controller.pause().stop().destroy(); shadowOf(Looper.getMainLooper()).idle(); controller = null;
        assertEquals(0, SdkClientShadow.calls); assertEquals(0, RiskStartupShadow.calls);
    }
    @Test public void desktopEntryDoesNotStartEitherPipelineBeforeAcceptance() {
        open(null);
        assertEquals(0, SdkClientShadow.calls); assertEquals(0, RiskStartupShadow.calls);
        assertEquals(AdSdkState.Status.NOT_STARTED, services().adSdk.state().status());
        assertFalse(services().device.oaidResult().isDone());
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }
    @Test public void acceptingStartsBothPipelinesImmediatelyWithoutWaitingForOaid() {
        open(null);
        ShadowAlertDialog.getLatestAlertDialog().getButton(AlertDialog.BUTTON_POSITIVE).performClick();
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, SdkClientShadow.calls); assertEquals(1, RiskStartupShadow.calls);
        assertEquals(AdSdkState.Status.STARTING, services().adSdk.state().status());
        assertFalse(services().device.oaidResult().isDone()); assertFalse(RiskStartupShadow.result.isDone());
    }
    @Test public void businessAndLocalContentAreStartedBeforeEnteringBlockingSdkApi() {
        java.util.concurrent.atomic.AtomicBoolean entered = new java.util.concurrent.atomic.AtomicBoolean();
        SdkClientShadow.onStart = () -> {
            assertEquals(1, RiskStartupShadow.calls);
            assertNotNull(ReflectionHelpers.getField(controller.get(), "content"));
            assertEquals(Looper.getMainLooper(), Looper.myLooper());
            assertFalse(RiskStartupShadow.result.isDone());
            entered.set(true);
        };
        open("gc.cp.jsj://open?channel=test"); assertTrue(entered.get());
    }
    @Test @Config(sdk = 26) public void legacyAndroidStartsSdkBeforeTheMainThreadBoundOaidRequest() {
        SdkClientShadow.onStart = () -> assertEquals(0, RiskStartupShadow.calls);
        open("gc.cp.jsj://open?channel=test");
        assertEquals(1, SdkClientShadow.calls); assertEquals(1, RiskStartupShadow.calls);
    }
    @Test public void channelLinkSkipsDialogAndRepeatedIntentDoesNotRestartSdk() {
        MainActivity activity = open("gc.cp.jsj://open?channel=honor_test&media=jrtt");
        assertEquals(1, SdkClientShadow.calls); assertEquals(1, RiskStartupShadow.calls);
        assertEquals("honor_test", RiskStartupShadow.entry.get("channel"));
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog();
        assertTrue(dialog == null || !dialog.isShowing());
        assertFalse(activity.getPreferences(0).getBoolean("accepted_policy_1", false));
        controller.newIntent(new Intent(Intent.ACTION_VIEW, Uri.parse("gc.cp.jsj://open?channel=second")));
        assertEquals(1, SdkClientShadow.calls); assertEquals("second", RiskStartupShadow.entry.get("channel"));
    }
    @Test public void actualActivityKeepsLaunchScreenUntilRiskHasResultEvenWhenSdkSucceeded() throws Exception {
        MainActivity activity = open("gc.cp.jsj://open?channel=");
        SdkClientShadow.callback.success(); shadowOf(Looper.getMainLooper()).idle();
        assertNotNull(ReflectionHelpers.getField(activity, "launchPanel"));
        RiskStartupShadow.result.complete(RiskDecision.fail("TEST", "test risk rejection"));
        long deadline = System.nanoTime() + 15_000_000_000L;
        while (ReflectionHelpers.getField(activity, "launchPanel") != null && System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10);
        }
        assertNull(ReflectionHelpers.getField(activity, "launchPanel"));
        assertTrue(services().adSdk.isReady());
    }

    @Test public void sdkSynchronousWorkCannotRestartTheDeadlineOfAnAlreadyFinishedRiskRound() {
        java.util.concurrent.atomic.AtomicLong finishedAt = new java.util.concurrent.atomic.AtomicLong();
        SdkClientShadow.onStart = () -> {
            finishedAt.set(android.os.SystemClock.elapsedRealtime());
            RiskStartupShadow.result.complete(RiskDecision.fail("TEST", "done while UI is blocked"));
            org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofSeconds(3));
        };
        MainActivity activity = open("gc.cp.jsj://open?channel=test");
        LaunchReadinessGate gate = ReflectionHelpers.getField(activity, "launchGate");
        assertEquals(finishedAt.get() + 5000, gate.sdkWaitDeadlineMillis());
        assertNotNull(ReflectionHelpers.getField(activity, "launchPanel"));
    }
    private void enableSplash() throws Exception {
        services().adConfig.update(new org.json.JSONObject("{\"config\":{\"adConfig\":{\"placements\":{\"launchSplash\":{\"type\":\"splash\",\"codeId\":\"105007996\"}}}}}"));
    }
    private void completeRisk(RiskDecision decision) {
        services().risk.result = gc.cp.jsj.risk.RiskState.completed(1, decision, gc.cp.jsj.risk.RiskState.Reporting.PENDING, "");
        RiskStartupShadow.result.complete(decision);
    }
    private void awaitGate() throws Exception {
        long deadline = System.nanoTime() + 15_000_000_000L;
        while (System.nanoTime() < deadline) {
            shadowOf(Looper.getMainLooper()).idle();
            if (SplashShadow.starts > 0 || ReflectionHelpers.getField(controller.get(), "launchPanel") == null) return;
            Thread.sleep(10);
        }
        fail("Startup gate did not complete");
    }
    @Test public void configuredSplashWaitsForRiskAndSdkAndFailureEntersHomeWithDebugReason() throws Exception {
        MainActivity activity = open("gc.cp.jsj://open?channel=test"); enableSplash();
        SdkClientShadow.callback.success(); shadowOf(Looper.getMainLooper()).idle();
        assertEquals(0, SplashShadow.starts);
        completeRisk(RiskDecision.pass("WHITELIST", "test")); awaitGate();
        assertEquals(1, SplashShadow.starts); assertEquals("105007996", SplashShadow.codeId);
        assertNotNull(ReflectionHelpers.getField(activity, "launchPanel"));
        SplashShadow.complete.accept("20005: detailed failure");
        assertNull(ReflectionHelpers.getField(activity, "launchPanel"));
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog(); assertTrue(dialog.isShowing());
        assertTrue(((android.widget.TextView) dialog.findViewById(android.R.id.message)).getText().toString().contains("detailed failure"));
    }
    @Test public void failedRiskSkipsEvenConfiguredSplash() throws Exception {
        MainActivity activity = open("gc.cp.jsj://open?channel=test"); enableSplash();
        SdkClientShadow.callback.success(); completeRisk(RiskDecision.fail("BLACKLIST", "test")); awaitGate();
        assertEquals(0, SplashShadow.starts); assertNull(ReflectionHelpers.getField(activity, "launchPanel"));
    }
    @Test public void passingRiskWithNoPlacementEntersHome() throws Exception {
        MainActivity activity = open("gc.cp.jsj://open?channel=test"); services().adConfig.clear();
        SdkClientShadow.callback.success(); completeRisk(RiskDecision.pass("PASSED", "test")); awaitGate();
        assertEquals(0, SplashShadow.starts); assertNull(ReflectionHelpers.getField(activity, "launchPanel"));
    }

    @Test public void sdkWaitTimeoutEntersHomeWithoutTryingConfiguredSplash() throws Exception {
        MainActivity activity = open("gc.cp.jsj://open?channel=test"); enableSplash();
        completeRisk(RiskDecision.pass("PASSED", "test"));
        shadowOf(Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(5)); awaitGate();
        assertEquals(0, SplashShadow.starts); assertNull(ReflectionHelpers.getField(activity, "launchPanel"));
    }

}
