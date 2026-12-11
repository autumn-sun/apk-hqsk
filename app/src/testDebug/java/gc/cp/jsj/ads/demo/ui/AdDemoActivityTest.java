package gc.cp.jsj.ads.demo.ui;

import android.app.AlertDialog;
import android.content.Intent;
import android.os.Bundle;
import android.os.Looper;
import android.view.View;
import android.widget.*;
import gc.cp.jsj.*;
import gc.cp.jsj.ads.core.AdSdkClient;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.core.DemoAdRequest;
import gc.cp.jsj.ads.demo.gromore.DemoRequests;
import gc.cp.jsj.ads.gromore.GromoreSdkClient;
import gc.cp.jsj.risk.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.shadows.ShadowAlertDialog;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = JsjApplication.class, shadows = {
        AdDemoActivityTest.InitShadow.class, AdDemoActivityTest.RequestsShadow.class})
public final class AdDemoActivityTest {
    @Implements(value = GromoreSdkClient.class, isInAndroidSdk = false)
    public static class InitShadow {
        @Implementation protected void start(AdSdkClient.Callback callback) { callback.success(); }
    }
    @Implements(value = DemoRequests.class, isInAndroidSdk = false)
    public static class RequestsShadow {
        static int creates;
        static int width, height;
        static FakeRequest last;
        static String selectedScene;
        @Implementation protected static DemoAdRequest create(DemoAdFormat format, String scene, android.app.Activity activity, FrameLayout container) {
            creates++; selectedScene = scene; width = container.getWidth(); height = container.getHeight(); last = new FakeRequest(); return last;
        }
    }
    public static final class FakeRequest implements DemoAdRequest {
        Callback callback; int shows, closes;
        @Override public void load(Callback value) { callback = value; }
        @Override public void show() { shows++; callback.shown(); }
        @Override public void close() { closes++; }
    }
    private ActivityController<AdDemoActivity> controller;
    @Before public void reset() throws Exception {
        RequestsShadow.creates = 0; RequestsShadow.last = null;
        services().adConfig.update(new org.json.JSONObject("{\"config\":{\"adConfig\":{\"placements\":{\"launchSplash\":{\"codeId\":\"105007996\",\"type\":\"splash\"},\"tabSwitch\":{\"codeId\":\"105010461\",\"type\":\"reward\"}}}}}"));
    }
    @After public void close() { if (controller != null) controller.pause().stop().destroy(); }
    private AppServices services() { return ((JsjApplication) RuntimeEnvironment.getApplication()).services(); }
    private AdDemoActivity open(Bundle state) {
        Intent intent = new Intent(RuntimeEnvironment.getApplication(), AdDemoActivity.class).putExtra(AdDemoActivity.EXTRA_FORMAT, "REWARD");
        controller = Robolectric.buildActivity(AdDemoActivity.class, intent);
        controller.create(state).start().resume().visible();
        FrameLayout container = ReflectionHelpers.getField(controller.get(), "adContainer"); container.layout(0, 0, 1080, 1500);
        shadowOf(Looper.getMainLooper()).idle(); return controller.get();
    }
    @Test public void notReadySdkShowsReasonWithoutCallingAdLoader() {
        open(null); assertEquals(0, RequestsShadow.creates);
        TextView message = ShadowAlertDialog.getLatestAlertDialog().findViewById(android.R.id.message);
        assertTrue(message.getText().toString().contains("NOT_STARTED")); assertTrue(message.getText().toString().contains("-10000"));
    }
    @Test public void selectedSceneDeterminesActualFormatAndCodeRatherThanStaleIntentFormat() throws Exception {
        services().adSdk.start();
        services().adConfig.update(new org.json.JSONObject("{\"config\":{\"adConfig\":{\"placements\":{\"anotherReward\":{\"type\":\"reward\",\"codeId\":\"222\"}}}}}"));
        Intent intent = new Intent(RuntimeEnvironment.getApplication(),AdDemoActivity.class)
                .putExtra(AdDemoActivity.EXTRA_SCENE,"anotherReward").putExtra(AdDemoActivity.EXTRA_FORMAT,"SPLASH");
        controller=Robolectric.buildActivity(AdDemoActivity.class,intent).create().start().resume().visible();
        FrameLayout container=ReflectionHelpers.getField(controller.get(),"adContainer"); container.layout(0,0,1080,1500);
        shadowOf(Looper.getMainLooper()).idle();
        assertEquals("anotherReward",RequestsShadow.selectedScene);
        assertEquals("222",ReflectionHelpers.getField(controller.get(),"codeId"));
        assertNull(ReflectionHelpers.getField(controller.get(),"splashLayout"));
    }
    @Test public void explicitlyAllowedDemoBypassDoesNotModifyFailedRiskResult() {
        services().adSdk.start();
        RiskState risk = RiskState.completed(7, RiskDecision.fail("TEST", "risk denied"), RiskState.Reporting.SUCCEEDED, "");
        services().risk.result = risk; open(null);
        assertEquals(1, RequestsShadow.creates); FakeRequest request = RequestsShadow.last;
        request.callback.loaded(); request.callback.ready(); shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, request.shows); assertSame(risk, services().risk.result);
    }
    @Test public void sdkFailureIsVisibleAndRetryUsesNewAttemptAndCleansOldOne() {
        services().adSdk.start(); AdDemoActivity activity = open(null); FakeRequest first = RequestsShadow.last;
        first.callback.fail("加载", 9012, "ADN returned no fill"); shadowOf(Looper.getMainLooper()).idle();
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog(); TextView message = dialog.findViewById(android.R.id.message);
        assertTrue(message.getText().toString().contains("9012")); assertTrue(message.getText().toString().contains("ADN returned no fill"));
        Button retry = ReflectionHelpers.getField(activity, "retry"); assertTrue(retry.isEnabled()); retry.performClick();
        assertEquals(2, RequestsShadow.creates); assertEquals(1, first.closes); assertNotSame(first, RequestsShadow.last);
    }
    @Test public void exitingReleasesRequestAndIgnoresLateFailureDialog() {
        services().adSdk.start(); open(null); FakeRequest request = RequestsShadow.last;
        controller.pause().stop().destroy(); controller = null;
        request.callback.fail("late", 44, "late failure"); shadowOf(Looper.getMainLooper()).idle(); assertEquals(1, request.closes);
        AlertDialog dialog = ShadowAlertDialog.getLatestAlertDialog(); assertTrue(dialog == null || !dialog.isShowing());
    }
    @Test public void restoredActivityDoesNotAutomaticallyRequestAnotherRealAd() {
        services().adSdk.start(); open(null); Bundle saved = new Bundle(); controller.saveInstanceState(saved).pause().stop().destroy();
        controller = null; AdDemoActivity restored = open(saved); assertEquals(1, RequestsShadow.creates);
        TextView status = ReflectionHelpers.getField(restored, "status"); assertTrue(status.getText().toString().contains("页面已恢复"));
    }
    private SplashDemoLayout openFullscreenSplash() {
        services().adSdk.start();
        Intent intent = new Intent(RuntimeEnvironment.getApplication(), AdDemoActivity.class).putExtra(AdDemoActivity.EXTRA_FORMAT, "SPLASH");
        controller = Robolectric.buildActivity(AdDemoActivity.class, intent).create().start().resume();
        SplashDemoLayout layout = ReflectionHelpers.getField(controller.get(), "splashLayout");
        layout.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY));
        layout.layout(0, 0, 1080, 2400); shadowOf(Looper.getMainLooper()).idle(); return layout;
    }
    @Test public void splashRequestsFullWindowAndHidesDiagnosticsUntilClose() {
        SplashDemoLayout layout = openFullscreenSplash();
        FrameLayout container = ReflectionHelpers.getField(controller.get(), "adContainer");
        assertEquals(1080, RequestsShadow.width); assertEquals(2400, RequestsShadow.height);
        assertEquals(layout.getHeight(), container.getHeight()); assertEquals(0, container.getTop());
        View panel = layout.getChildAt(1); assertEquals(View.VISIBLE, panel.getVisibility());
        RequestsShadow.last.callback.loaded(); RequestsShadow.last.callback.ready(); shadowOf(Looper.getMainLooper()).idle();
        assertEquals(1, RequestsShadow.last.shows); assertEquals(View.GONE, panel.getVisibility());
        RequestsShadow.last.callback.closed(); shadowOf(Looper.getMainLooper()).idle(); assertEquals(View.VISIBLE, panel.getVisibility());
    }
    @Test public void splashFailureRestoresDebugPanelAndErrorDetails() {
        SplashDemoLayout layout = openFullscreenSplash();
        RequestsShadow.last.callback.ready(); shadowOf(Looper.getMainLooper()).idle();
        assertEquals(View.GONE, layout.getChildAt(1).getVisibility());
        RequestsShadow.last.callback.fail("展示", 91, "test reason"); shadowOf(Looper.getMainLooper()).idle();
        assertEquals(View.VISIBLE, layout.getChildAt(1).getVisibility());
        assertTrue(ShadowAlertDialog.getLatestAlertDialog().isShowing());
    }
}
