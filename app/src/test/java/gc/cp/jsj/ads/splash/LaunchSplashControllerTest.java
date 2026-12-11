package gc.cp.jsj.ads.splash;

import android.app.Activity;
import android.os.Looper;
import android.view.View;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.manager.MediationSplashManager;
import com.bytedance.sdk.openadsdk.mediation.manager.MediationAdEcpmInfo;
import gc.cp.jsj.support.TrackingFixture;
import gc.cp.jsj.ads.tracking.AdTracker;
import java.util.Collections;
import java.lang.reflect.Proxy;
import java.time.Duration;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class,
        instrumentedPackages = "com.bytedance.sdk.openadsdk", shadows = LaunchSplashControllerTest.SdkShadow.class)
public class LaunchSplashControllerTest {
    @Implements(TTAdSdk.class) public static class SdkShadow {
        static TTAdManager manager;
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static TTAdManager getAdManager() { return manager; }
    }
    private ActivityController<Activity> host;
    private LaunchSplashController request;
    private FrameLayout root;
    private TTAdNative.CSJSplashAdListener events;
    private CSJSplashAd.SplashAdListener interaction;
    private CSJSplashAd ad;
    private View view;
    private AdSlot slot;
    private int requests, completions, destroys;
    private String failure;
    private TrackingFixture tracking;
    @SuppressWarnings("unchecked") private <T> T proxy(Class<T> type, java.util.function.BiFunction<String,Object[],Object> body) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (object, method, args) -> {
            Object result = body.apply(method.getName(), args);
            if (result != null) return result;
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            return null;
        });
    }
    private CSJAdError error(int code, String reason) {
        return new CSJAdError() {
            @Override public int getCode() { return code; }
            @Override public String getMsg() { return reason; }
        };
    }
    @Before public void setup() throws Exception {
        tracking = new TrackingFixture(); tracking.ready();
        tracking.tracker.init(new org.json.JSONObject("{\"config\":{\"event_switch\":1}}"), Collections.emptyMap(), "MainActivity");
        host = Robolectric.buildActivity(Activity.class).setup();
        root = new FrameLayout(host.get()); host.get().setContentView(root); view = new View(host.get());
        MediationSplashManager manager = proxy(MediationSplashManager.class, (name, args) -> {
            if (name.equals("getBestEcpm") || name.equals("getShowEcpm")) return new MediationAdEcpmInfo() {
                @Override public String getSdkName() { return name.equals("getShowEcpm") ? "gdt" : "pangle"; }
                @Override public String getEcpm() { return "123"; }
            };
            if (name.equals("destroy")) destroys++; return null;
        });
        ad = proxy(CSJSplashAd.class, (name,args) -> switch (name) {
            case "getSplashView" -> view;
            case "getMediationManager" -> manager;
            case "setSplashAdListener" -> { interaction = (CSJSplashAd.SplashAdListener) args[0]; yield null; }
            default -> null;
        });
        TTAdNative loader = proxy(TTAdNative.class, (name,args) -> {
            if (name.equals("loadSplashAd")) { requests++; slot = (AdSlot) args[0]; events = (TTAdNative.CSJSplashAdListener) args[1]; }
            return null;
        });
        SdkShadow.manager = proxy(TTAdManager.class, (name,args) -> name.equals("createAdNative") ? loader : null);
        request = new LaunchSplashController(host.get(), root, "123456789", true, error -> { completions++; failure = error; },
                new AdTracker(tracking.tracker, () -> android.os.SystemClock.elapsedRealtime(), ignored -> {})
                        .newRequest("123456789", "launchSplash", false));
        request.start(); draw();
    }
    private void draw() {
        root.measure(View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2412, View.MeasureSpec.EXACTLY));
        root.layout(0,0,1080,2412); root.getViewTreeObserver().dispatchOnPreDraw();
    }
    @After public void close() { request.close(); host.pause().stop().destroy(); }
    @Test public void requestsActualFullWindowSizeAndShowsOnlyAfterRendering() {
        assertEquals(1, requests); assertEquals("123456789", slot.getCodeId());
        assertEquals(1080, slot.getImgAcceptedWidth()); assertEquals(2412, slot.getImgAcceptedHeight());
        events.onSplashLoadSuccess(ad); assertNull(view.getParent());
        events.onSplashRenderSuccess(ad); assertNotNull(view.getParent()); assertEquals(0, completions);
        interaction.onSplashAdShow(ad); interaction.onSplashAdClose(ad, 0);
        assertEquals(1, completions); assertEquals("", failure); assertEquals(1, destroys);
        interaction.onSplashAdClose(ad, 0); assertEquals(1, completions); assertEquals(1, destroys);
    }
    @Test public void sdkFailurePreservesUnderlyingReasonAndCompletesOnce() {
        events.onSplashLoadFail(error(20005, "40021 SHA1 mismatch"));
        assertEquals(1, completions); assertTrue(failure.contains("20005")); assertTrue(failure.contains("40021 SHA1 mismatch"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6)); assertEquals(1, completions);
    }
    @Test public void missingCallbackTimesOutAndDisposesLateAd() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(5));
        assertEquals(0, completions);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals(1, completions); assertTrue(failure.contains("8 秒"));
        events.onSplashLoadSuccess(ad); events.onSplashRenderSuccess(ad);
        assertNull(view.getParent()); assertEquals(1, destroys); assertEquals(1, completions);
    }
    @Test public void successfulAdAfterSixSecondsCanStillBeDisplayed() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(6));
        assertEquals(0, completions);
        events.onSplashLoadSuccess(ad); events.onSplashRenderSuccess(ad);
        assertNotNull(view.getParent()); interaction.onSplashAdShow(ad);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(3));
        assertEquals(0, completions);
        interaction.onSplashAdClose(ad, 0); assertEquals(1, completions);
        assertEquals("", failure);
    }
    @Test public void pausedActivityDefersDisplayUntilResume() {
        request.pause(); events.onSplashRenderSuccess(ad); assertNull(view.getParent());
        request.resume(); assertNotNull(view.getParent());
    }
    @Test public void destroyingHostDoesNotNavigateOrShowLateErrors() {
        request.close(); events.onSplashRenderSuccess(ad);
        events.onSplashLoadFail(error(99,"late"));
        assertEquals(0, completions); assertEquals(1, destroys); assertNull(view.getParent());
    }
    @Test public void realSdkCallbacksReportOneResponseShowAndClickWithoutDemoExtra() throws Exception {
        events.onSplashLoadSuccess(ad); events.onSplashRenderSuccess(ad); events.onSplashLoadSuccess(ad);
        interaction.onSplashAdShow(ad); interaction.onSplashAdShow(ad);
        interaction.onSplashAdClick(ad); interaction.onSplashAdClick(ad);
        interaction.onSplashAdClose(ad,0); interaction.onSplashAdClick(ad);
        assertEquals(4,tracking.events.size());
        for(int i=0;i<4;i++) {
            var event=tracking.events.get(i).getJSONObject(0);
            assertEquals(i+1,event.getInt("eventType"));
            assertEquals("123456789",event.getString("adnCode"));
            if (i == 0) assertFalse(event.has("advId"));
            else assertEquals(i == 1 ? 9 : 6,event.getInt("advId"));
            assertFalse(event.has("extra"));
        }
    }
    @Test public void loadFailureAndLateRenderFailureOnlyReportOneFailedResponse() throws Exception {
        events.onSplashLoadFail(error(20005,"SDK all ADNs failed"));
        events.onSplashRenderFail(ad,error(20005,"duplicate"));
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(10));
        assertEquals(2,tracking.events.size());
        var event=tracking.events.get(1).getJSONObject(0);
        assertEquals(2,event.getInt("eventType")); assertEquals(0,event.getInt("eventResult"));
        assertTrue(event.getString("eventReason").contains("code=20005"));
        assertTrue(event.getString("eventReason").contains("SDK all ADNs failed"));
    }
    @Test public void renderFailureBeforeLoadCallbackOnlyReportsFive() throws Exception {
        events.onSplashRenderFail(ad,error(3,"render failed"));
        assertEquals(2,tracking.events.size());
        assertEquals(5,tracking.events.get(1).getJSONObject(0).getInt("eventType"));
        assertEquals(9,tracking.events.get(1).getJSONObject(0).getInt("advId"));
    }
    @Test public void missingLoadCallbackTimesOutAsTwo() throws Exception {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(8));
        assertEquals(2,tracking.events.size());
        assertEquals(2,tracking.events.get(1).getJSONObject(0).getInt("eventType"));
    }
    @Test public void timeoutAfterLoadSuccessIsRenderErrorAndKeepsSuccessfulResponse() throws Exception {
        events.onSplashLoadSuccess(ad);
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(8));
        assertEquals(3,tracking.events.size());
        assertEquals(1,tracking.events.get(1).getJSONObject(0).getInt("eventResult"));
        assertEquals(5,tracking.events.get(2).getJSONObject(0).getInt("eventType"));
    }
}
