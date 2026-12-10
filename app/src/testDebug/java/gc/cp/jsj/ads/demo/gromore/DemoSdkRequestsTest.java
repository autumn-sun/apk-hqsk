package gc.cp.jsj.ads.demo.gromore;

import android.app.*;
import android.view.View;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.ad.MediationExpressRenderListener;
import com.bytedance.sdk.openadsdk.mediation.manager.*;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.core.DemoAdRequest;
import java.lang.reflect.*;
import java.util.*;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.android.controller.ActivityController;
import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = gc.cp.jsj.JsjApplication.class, instrumentedPackages = "com.bytedance.sdk.openadsdk",
        shadows = DemoSdkRequestsTest.SdkShadow.class)
public final class DemoSdkRequestsTest {
    @Implements(TTAdSdk.class)
    public static class SdkShadow {
        static TTAdManager manager;
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static TTAdManager getAdManager() { return manager; }
    }
    private ActivityController<Activity> controller;
    private Activity activity;
    private FrameLayout container;
    private Object listener, interaction, expressListener;
    private AdSlot slot;
    private String loadMethod, reason;
    private int loads, ready, shown, code, shows, destroys, renders, registrations;
    private boolean express = true;
    private View sdkView;
    private final DemoAdRequest.Callback callback = new DemoAdRequest.Callback() {
        @Override public void loaded() { loads++; }
        @Override public void ready() { ready++; }
        @Override public void shown() { shown++; }
        @Override public void clicked() {}
        @Override public void closed() {}
        @Override public void note(String message) {}
        @Override public void fail(String stage, int value, String message) { code = value; reason = message; }
    };
    @SuppressWarnings("unchecked") private <T> T proxy(Class<T> type, java.util.function.BiFunction<String,Object[],Object> body) {
        return (T) Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type}, (p, method, args) -> {
            Object value = body.apply(method.getName(), args);
            if (value != null) return value;
            if (method.getReturnType() == boolean.class) return false;
            if (method.getReturnType() == int.class) return 0;
            return null;
        });
    }
    @Before public void setup() throws Exception {
        gc.cp.jsj.AppServices.from(RuntimeEnvironment.getApplication()).adConfig.update(new org.json.JSONObject("{\"config\":{\"adConfig\":{\"placements\":{\"launchSplash\":{\"codeId\":\"105007996\",\"type\":\"splash\"},\"homeInterstitial\":{\"codeId\":\"105011512\",\"type\":\"interstitial\"},\"rewardVideo\":{\"codeId\":\"105010461\",\"type\":\"reward\"},\"homeFeed\":{\"codeId\":\"105009592\",\"type\":\"feed\"}}}}}"));
        controller = Robolectric.buildActivity(Activity.class).setup(); activity = controller.get(); container = new FrameLayout(activity);
        container.layout(0, 0, 1080, 1500); sdkView = new View(activity);
        TTAdNative loader = proxy(TTAdNative.class, (name, args) -> { loadMethod = name; slot = (AdSlot) args[0]; listener = args[1]; return null; });
        SdkShadow.manager = proxy(TTAdManager.class, (name, args) -> name.equals("createAdNative") ? loader : null);
    }
    @After public void close() { controller.pause().stop().destroy(); }
    private MediationBaseManager manager(Class<? extends MediationBaseManager> type) {
        return proxy(type, (name, args) -> switch (name) {
            case "isReady" -> true;
            case "isExpress" -> express;
            case "destroy" -> { destroys++; yield null; }
            case "getAdLoadInfo" -> List.of();
            default -> null;
        });
    }
    private <T> T ad(Class<T> type, MediationBaseManager manager) {
        return proxy(type, (name, args) -> switch (name) {
            case "getMediationManager" -> manager;
            case "setFullScreenVideoAdInteractionListener", "setRewardAdInteractionListener", "setSplashAdListener" -> { interaction = args[0]; yield null; }
            case "setExpressRenderListener" -> { expressListener = args[0]; yield null; }
            case "showFullScreenVideoAd", "showRewardVideoAd" -> { shows++; yield null; }
            case "getSplashView", "getAdView" -> sdkView;
            case "render" -> { renders++; yield null; }
            case "destroy" -> { destroys++; yield null; }
            case "registerViewForInteraction" -> { registrations++; interaction = args[args.length - 1]; yield null; }
            case "getImageList" -> List.of();
            default -> null;
        });
    }
    @Test public void splashUsesCorrectSlotAndOnlyRenderedAdBecomesReady() {
        var request = new SplashDemoRequest(activity, container); request.load(callback);
        assertEquals("loadSplashAd", loadMethod); assertEquals("105007996", slot.getCodeId());
        assertEquals(container.getWidth(), slot.getImgAcceptedWidth());
        assertEquals(container.getHeight(), slot.getImgAcceptedHeight());
        float density = activity.getResources().getDisplayMetrics().density;
        assertEquals(container.getWidth() / density, slot.getExpressViewAcceptedWidth(), 0.01f);
        assertEquals(container.getHeight() / density, slot.getExpressViewAcceptedHeight(), 0.01f);
        CSJSplashAd ad = ad(CSJSplashAd.class, manager(MediationSplashManager.class));
        var events = (TTAdNative.CSJSplashAdListener) listener; events.onSplashLoadSuccess(ad); assertEquals(0, ready);
        events.onSplashRenderSuccess(ad); assertEquals(1, ready); request.show(); assertSame(sdkView, container.getChildAt(0));
        ((CSJSplashAd.SplashAdListener) interaction).onSplashAdShow(ad); assertEquals(1, shown); request.close(); assertEquals(1, destroys);
    }
    @Test public void interstitialUsesUnifiedApiAndSdkShowCallback() {
        var request = new InterstitialDemoRequest(activity, container); request.load(callback);
        assertEquals("loadFullScreenVideoAd", loadMethod); assertEquals("105011512", slot.getCodeId());
        TTFullScreenVideoAd ad = ad(TTFullScreenVideoAd.class, manager(MediationFullScreenManager.class));
        ((TTAdNative.FullScreenVideoAdListener) listener).onFullScreenVideoAdLoad(ad); assertEquals(1, ready);
        request.show(); assertEquals(1, shows); assertEquals(0, shown);
        ((TTFullScreenVideoAd.FullScreenVideoAdInteractionListener) interaction).onAdShow(); assertEquals(1, shown);
        request.close(); request.close(); assertEquals(1, destroys);
    }
    @Test public void rewardUsesCorrectSlotAndCleansUpLateCacheAfterExit() {
        var request = new RewardDemoRequest(activity, container); request.load(callback);
        assertEquals("loadRewardVideoAd", loadMethod); assertEquals("105010461", slot.getCodeId()); request.close();
        TTRewardVideoAd ad = ad(TTRewardVideoAd.class, manager(MediationRewardManager.class));
        ((TTAdNative.RewardVideoAdListener) listener).onRewardVideoCached(ad); assertEquals(0, ready); assertEquals(1, destroys);
    }
    @Test public void rewardReturnsRawSdkFailureReason() {
        var request = new RewardDemoRequest(activity, container); request.load(callback);
        ((TTAdNative.RewardVideoAdListener) listener).onError(40001, "[{\"adn_name\":\"gdt\",\"error_msg\":\"empty\"}]");
        assertEquals(40001, code); assertTrue(reason.contains("adn_name")); assertTrue(reason.contains("empty")); request.close();
    }
    @Test public void expressFeedUsesRealSdkAdViewAfterRendering() {
        var request = new FeedDemoRequest(activity, container); request.load(callback);
        assertEquals("loadFeedAd", loadMethod); assertEquals("105009592", slot.getCodeId());
        TTFeedAd ad = ad(TTFeedAd.class, manager(MediationNativeManager.class));
        ((TTAdNative.FeedAdListener) listener).onFeedAdLoad(List.of(ad)); assertEquals(1, renders); assertEquals(0, ready);
        ((MediationExpressRenderListener) expressListener).onRenderSuccess(new View(activity), 320, 200, true);
        assertEquals(1, ready); request.show(); assertSame(sdkView, container.getChildAt(0));
        ((MediationExpressRenderListener) expressListener).onAdShow(); assertEquals(1, shown); request.close(); assertEquals(1, destroys);
    }
    @Test public void nativeFeedRegistersRealClickAndExposureCallbacks() {
        express = false; var request = new FeedDemoRequest(activity, container); request.load(callback);
        TTFeedAd ad = ad(TTFeedAd.class, manager(MediationNativeManager.class));
        ((TTAdNative.FeedAdListener) listener).onFeedAdLoad(List.of(ad)); request.show(); assertEquals(1, registrations);
        ((TTNativeAd.AdInteractionListener) interaction).onAdShow(ad); assertEquals(1, shown); request.close(); assertEquals(1, destroys);
    }
    @Test public void emptyFeedListIsReportedAsFailure() {
        var request = new FeedDemoRequest(activity, container); request.load(callback);
        ((TTAdNative.FeedAdListener) listener).onFeedAdLoad(List.of()); assertEquals(-10004, code); assertEquals(0, ready); request.close();
    }
    @Test public void disposedSplashCleansLateRenderedAdWithoutPresenting() {
        var request = new SplashDemoRequest(activity, container); request.load(callback); request.close();
        CSJSplashAd ad = ad(CSJSplashAd.class, manager(MediationSplashManager.class));
        ((TTAdNative.CSJSplashAdListener) listener).onSplashRenderSuccess(ad); assertEquals(0, ready); assertEquals(1, destroys);
    }
}
