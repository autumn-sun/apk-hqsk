package gc.cp.jsj.ads.demo.gromore;

import android.app.*;
import android.view.View;
import android.widget.FrameLayout;
import com.bytedance.sdk.openadsdk.*;
import com.bytedance.sdk.openadsdk.mediation.ad.MediationExpressRenderListener;
import com.bytedance.sdk.openadsdk.mediation.manager.*;
import gc.cp.jsj.ads.demo.config.DemoAdFormat;
import gc.cp.jsj.ads.demo.core.DemoAdRequest;
import gc.cp.jsj.ads.demo.core.DemoAdSession;
import gc.cp.jsj.ads.tracking.AdTracker;
import gc.cp.jsj.support.TrackingFixture;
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
    private String loadSdk = "gdt", showSdk = "ks";
    private boolean priceUnavailable;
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
        configure(DemoAdFormat.INTERSTITIAL);
        controller = Robolectric.buildActivity(Activity.class).setup(); activity = controller.get(); container = new FrameLayout(activity);
        container.layout(0, 0, 1080, 1500); sdkView = new View(activity);
        TTAdNative loader = proxy(TTAdNative.class, (name, args) -> { loadMethod = name; slot = (AdSlot) args[0]; listener = args[1]; return null; });
        SdkShadow.manager = proxy(TTAdManager.class, (name, args) -> name.equals("createAdNative") ? loader : null);
    }
    private void configure(DemoAdFormat format) throws Exception {
        String id=switch(format) {
            case SPLASH -> "105007996"; case INTERSTITIAL -> "105011512";
            case REWARD -> "105010461"; case FEED -> "105009592";
        };
        var placements=new org.json.JSONObject().put("launchSplash",new org.json.JSONObject().put("type","splash").put("codeId","105007996"))
                .put("tabSwitch",new org.json.JSONObject().put("type",format.type).put("codeId",id));
        gc.cp.jsj.AppServices.from(RuntimeEnvironment.getApplication()).adConfig.update(new org.json.JSONObject()
                .put("config",new org.json.JSONObject().put("adConfig",new org.json.JSONObject().put("placements",placements))));
    }
    @After public void close() { controller.pause().stop().destroy(); }
    private MediationBaseManager manager(Class<? extends MediationBaseManager> type) {
        return proxy(type, (name, args) -> switch (name) {
            case "isReady" -> true;
            case "isExpress" -> express;
            case "destroy" -> { destroys++; yield null; }
            case "getAdLoadInfo" -> List.of();
            case "getBestEcpm", "getShowEcpm" -> new MediationAdEcpmInfo() {
                @Override public String getSdkName() { return name.equals("getShowEcpm") ? showSdk : loadSdk; }
                @Override public String getEcpm() {
                    if (priceUnavailable) throw new IllegalStateException("SDK price not available");
                    return "123";
                }
            };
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
    @Test public void splashUsesCorrectSlotAndOnlyRenderedAdBecomesReady() throws Exception {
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
    @Test public void interstitialUsesUnifiedApiAndSdkShowCallback() throws Exception {
        var request = new InterstitialDemoRequest(activity, container); request.load(callback);
        assertEquals("loadFullScreenVideoAd", loadMethod); assertEquals("105011512", slot.getCodeId());
        TTFullScreenVideoAd ad = ad(TTFullScreenVideoAd.class, manager(MediationFullScreenManager.class));
        ((TTAdNative.FullScreenVideoAdListener) listener).onFullScreenVideoAdLoad(ad); assertEquals(1, ready);
        request.show(); assertEquals(1, shows); assertEquals(0, shown);
        ((TTFullScreenVideoAd.FullScreenVideoAdInteractionListener) interaction).onAdShow(); assertEquals(1, shown);
        request.close(); request.close(); assertEquals(1, destroys);
    }
    @Test public void rewardUsesCorrectSlotAndCleansUpLateCacheAfterExit() throws Exception {
        configure(DemoAdFormat.REWARD);
        var request = new RewardDemoRequest(activity, container); request.load(callback);
        assertEquals("loadRewardVideoAd", loadMethod); assertEquals("105010461", slot.getCodeId()); request.close();
        TTRewardVideoAd ad = ad(TTRewardVideoAd.class, manager(MediationRewardManager.class));
        ((TTAdNative.RewardVideoAdListener) listener).onRewardVideoCached(ad); assertEquals(0, ready); assertEquals(1, destroys);
    }
    @Test public void rewardReturnsRawSdkFailureReason() throws Exception {
        configure(DemoAdFormat.REWARD);
        var request = new RewardDemoRequest(activity, container); request.load(callback);
        ((TTAdNative.RewardVideoAdListener) listener).onError(40001, "[{\"adn_name\":\"gdt\",\"error_msg\":\"empty\"}]");
        assertEquals(40001, code); assertTrue(reason.contains("adn_name")); assertTrue(reason.contains("empty")); request.close();
    }
    @Test public void expressFeedUsesRealSdkAdViewAfterRendering() throws Exception {
        configure(DemoAdFormat.FEED);
        var request = new FeedDemoRequest(activity, container); request.load(callback);
        assertEquals("loadFeedAd", loadMethod); assertEquals("105009592", slot.getCodeId());
        TTFeedAd ad = ad(TTFeedAd.class, manager(MediationNativeManager.class));
        ((TTAdNative.FeedAdListener) listener).onFeedAdLoad(List.of(ad)); assertEquals(1, renders); assertEquals(0, ready);
        ((MediationExpressRenderListener) expressListener).onRenderSuccess(new View(activity), 320, 200, true);
        assertEquals(1, ready); request.show(); assertSame(sdkView, container.getChildAt(0));
        ((MediationExpressRenderListener) expressListener).onAdShow(); assertEquals(1, shown); request.close(); assertEquals(1, destroys);
    }
    @Test public void nativeFeedRegistersRealClickAndExposureCallbacks() throws Exception {
        configure(DemoAdFormat.FEED);
        express = false; var request = new FeedDemoRequest(activity, container); request.load(callback);
        TTFeedAd ad = ad(TTFeedAd.class, manager(MediationNativeManager.class));
        ((TTAdNative.FeedAdListener) listener).onFeedAdLoad(List.of(ad)); request.show(); assertEquals(1, registrations);
        ((TTNativeAd.AdInteractionListener) interaction).onAdShow(ad); assertEquals(1, shown); request.close(); assertEquals(1, destroys);
    }
    @Test public void emptyFeedListIsReportedAsFailure() throws Exception {
        configure(DemoAdFormat.FEED);
        var request = new FeedDemoRequest(activity, container); request.load(callback);
        ((TTAdNative.FeedAdListener) listener).onFeedAdLoad(List.of()); assertEquals(-10004, code); assertEquals(0, ready); request.close();
    }
    @Test public void disposedSplashCleansLateRenderedAdWithoutPresenting() throws Exception {
        var request = new SplashDemoRequest(activity, container); request.load(callback); request.close();
        CSJSplashAd ad = ad(CSJSplashAd.class, manager(MediationSplashManager.class));
        ((TTAdNative.CSJSplashAdListener) listener).onSplashRenderSuccess(ad); assertEquals(0, ready); assertEquals(1, destroys);
    }
    private TrackingFixture tracking;
    @Test public void selectedPlacementUsesItsOwnCodeInsteadOfTheFormatsDefaultScene() throws Exception {
        var slots=new org.json.JSONObject().put("tabSwitch",new org.json.JSONObject().put("type","reward").put("codeId","111"))
                .put("secondReward",new org.json.JSONObject().put("type","reward").put("codeId","222"));
        gc.cp.jsj.AppServices.from(activity).adConfig.update(new org.json.JSONObject().put("config",new org.json.JSONObject()
                .put("adConfig",new org.json.JSONObject().put("placements",slots))));
        var request=DemoRequests.create(DemoAdFormat.REWARD,"secondReward",activity,container);
        request.load(callback); assertEquals("loadRewardVideoAd",loadMethod); assertEquals("222",slot.getCodeId()); request.close();
    }
    private DemoAdSession tracked(DemoAdRequest request, DemoAdFormat format) throws Exception {
        return tracked(request,format,false);
    }
    private DemoAdSession tracked(DemoAdRequest request, DemoAdFormat format, boolean expectFailure) throws Exception {
        tracking=new TrackingFixture(); tracking.ready();
        tracking.tracker.init(new org.json.JSONObject("{\"config\":{\"event_switch\":1}}"),Collections.emptyMap(),"/recipe/home");
        var session=new DemoAdSession(request,Runnable::run,(delay,action)->()->{},new DemoAdSession.Observer() {
            @Override public void status(DemoAdSession.State state,String message) {}
            @Override public void failure(String stage,int code,String reason) {
                if (!expectFailure) fail(stage+" "+reason);
            }
        },new AdTracker(tracking.tracker).newRequest(format.codeId(activity),format.scene,true));
        session.resume(); session.start(); return session;
    }
    private void reportsOnce(DemoAdFormat format, int loadSource, int showSource) throws Exception {
        assertEquals(4,tracking.events.size());
        for(int i=0;i<4;i++) {
            var event=tracking.events.get(i).getJSONObject(0);
            assertEquals(i+1,event.getInt("eventType"));
            assertEquals(format.codeId(activity),event.getString("adnCode"));
            if(i==0) assertFalse(event.has("advId"));
            else assertEquals(i==1 ? loadSource : showSource,event.getInt("advId"));
            assertTrue(new org.json.JSONObject(event.getString("extra")).getBoolean("adDemo"));
        }
    }
    @Test public void splashSdkCallbacksReachDemoTrackingAndRepeatedClickIsIgnored() throws Exception {
        loadSdk=showSdk="ylh";
        var session=tracked(new SplashDemoRequest(activity,container),DemoAdFormat.SPLASH);
        CSJSplashAd ad=ad(CSJSplashAd.class,manager(MediationSplashManager.class));
        var callbacks=(TTAdNative.CSJSplashAdListener)listener;
        callbacks.onSplashLoadSuccess(ad); callbacks.onSplashRenderSuccess(ad);
        var actions=(CSJSplashAd.SplashAdListener)interaction;
        actions.onSplashAdShow(ad); actions.onSplashAdShow(ad); actions.onSplashAdClick(ad); actions.onSplashAdClick(ad);
        actions.onSplashAdClose(ad,0); reportsOnce(DemoAdFormat.SPLASH,6,6); session.close();
    }
    @Test public void rewardLoadAndCacheCallbacksOnlyProduceOneReturnEvent() throws Exception {
        loadSdk=showSdk="baidu";
        configure(DemoAdFormat.REWARD);
        var session=tracked(new RewardDemoRequest(activity,container),DemoAdFormat.REWARD);
        TTRewardVideoAd ad=ad(TTRewardVideoAd.class,manager(MediationRewardManager.class));
        var callbacks=(TTAdNative.RewardVideoAdListener)listener;
        callbacks.onRewardVideoAdLoad(ad); callbacks.onRewardVideoCached(ad); callbacks.onRewardVideoCached();
        var actions=(TTRewardVideoAd.RewardAdInteractionListener)interaction;
        actions.onAdShow(); actions.onAdShow(); actions.onAdVideoBarClick(); actions.onAdVideoBarClick();
        actions.onAdClose(); reportsOnce(DemoAdFormat.REWARD,7,7); session.close();
    }
    @Test public void interstitialSdkCallbacksReachDemoTrackingOnce() throws Exception {
        loadSdk=showSdk="pangle";
        var session=tracked(new InterstitialDemoRequest(activity,container),DemoAdFormat.INTERSTITIAL);
        TTFullScreenVideoAd ad=ad(TTFullScreenVideoAd.class,manager(MediationFullScreenManager.class));
        var callbacks=(TTAdNative.FullScreenVideoAdListener)listener;
        callbacks.onFullScreenVideoAdLoad(ad); callbacks.onFullScreenVideoCached(ad); callbacks.onFullScreenVideoCached();
        var actions=(TTFullScreenVideoAd.FullScreenVideoAdInteractionListener)interaction;
        actions.onAdShow(); actions.onAdVideoBarClick(); actions.onAdVideoBarClick();
        actions.onAdClose(); reportsOnce(DemoAdFormat.INTERSTITIAL,9,9); session.close();
    }
    @Test public void expressFeedShowAndClickCallbacksAreTrackedOnce() throws Exception {
        loadSdk=showSdk="ks";
        configure(DemoAdFormat.FEED);
        var session=tracked(new FeedDemoRequest(activity,container),DemoAdFormat.FEED);
        TTFeedAd ad=ad(TTFeedAd.class,manager(MediationNativeManager.class));
        ((TTAdNative.FeedAdListener)listener).onFeedAdLoad(List.of(ad));
        var actions=(MediationExpressRenderListener)expressListener;
        actions.onRenderSuccess(sdkView,320,200,true); actions.onAdShow(); actions.onAdClick(); actions.onAdClick();
        reportsOnce(DemoAdFormat.FEED,10,10); session.close();
    }
    @Test public void nativeFeedCreativeAndAdClickCallbacksCountAsOneClick() throws Exception {
        express=false;
        configure(DemoAdFormat.FEED);
        var session=tracked(new FeedDemoRequest(activity,container),DemoAdFormat.FEED);
        TTFeedAd ad=ad(TTFeedAd.class,manager(MediationNativeManager.class));
        ((TTAdNative.FeedAdListener)listener).onFeedAdLoad(List.of(ad));
        var actions=(TTNativeAd.AdInteractionListener)interaction;
        actions.onAdShow(ad); actions.onAdClicked(sdkView,ad); actions.onAdCreativeClick(sdkView,ad);
        reportsOnce(DemoAdFormat.FEED,6,10); session.close();
    }

    @Test public void missingPriceDoesNotLoseSdkSourceOrInterruptAdCallbacks() throws Exception {
        priceUnavailable=true; loadSdk=showSdk="csj";
        var session=tracked(new SplashDemoRequest(activity,container),DemoAdFormat.SPLASH);
        CSJSplashAd ad=ad(CSJSplashAd.class,manager(MediationSplashManager.class));
        var callbacks=(TTAdNative.CSJSplashAdListener)listener;
        callbacks.onSplashLoadSuccess(ad); callbacks.onSplashRenderSuccess(ad);
        var actions=(CSJSplashAd.SplashAdListener)interaction;
        actions.onSplashAdShow(ad); actions.onSplashAdClick(ad); actions.onSplashAdClose(ad,0);
        reportsOnce(DemoAdFormat.SPLASH,9,9);
        for(var batch:tracking.events) assertFalse(batch.getJSONObject(0).has("price"));
        session.close();
    }
    @Test public void sdkLoadFailureAndLateRenderFailureOnlyReportTwo() throws Exception {
        var session=tracked(new SplashDemoRequest(activity,container),DemoAdFormat.SPLASH,true);
        var callbacks=(TTAdNative.CSJSplashAdListener)listener;
        callbacks.onSplashLoadFail(new CSJAdError() {
            @Override public int getCode() { return 10003; }
            @Override public String getMsg() { return "load timeout"; }
        });
        callbacks.onSplashRenderSuccess(null);
        assertEquals(2,tracking.events.size());
        assertEquals(2,tracking.events.get(1).getJSONObject(0).getInt("eventType"));
        session.close();
    }
    @Test public void emptyRenderedAdIsPresentationFailureWithoutInventedReturnEvent() throws Exception {
        var session=tracked(new SplashDemoRequest(activity,container),DemoAdFormat.SPLASH,true);
        ((TTAdNative.CSJSplashAdListener)listener).onSplashRenderSuccess(null);
        assertEquals(2,tracking.events.size());
        assertEquals(5,tracking.events.get(1).getJSONObject(0).getInt("eventType"));
        session.close();
    }
}
