package gc.cp.jsj.ads.tabs;

import gc.cp.jsj.ads.config.RemoteAdConfig;
import gc.cp.jsj.ads.core.AdMetadata;
import gc.cp.jsj.ads.core.AdRequest;
import gc.cp.jsj.ads.tracking.AdTracker;
import gc.cp.jsj.support.TrackingFixture;
import java.util.*;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public final class TabSwitchAdControllerTest {
    private static final class Clock implements TabSwitchAdController.Scheduler {
        private static final class Task { long due; Runnable run; boolean cancelled; }
        long now; final List<Task> tasks = new ArrayList<>();
        public TabSwitchAdController.Cancellation after(long millis, Runnable action) {
            var task = new Task(); task.due = now + millis; task.run = action; tasks.add(task);
            return () -> task.cancelled = true;
        }
        void advance(long millis) {
            now += millis;
            for (var task : new ArrayList<>(tasks)) if (!task.cancelled && task.due <= now) {
                task.cancelled = true; task.run.run();
            }
        }
    }
    private static final class Request implements AdRequest {
        Callback callback; int shows, closes;
        boolean throwShow;
        final String type, code;
        Request(RemoteAdConfig.Placement slot) { type = slot.type; code = slot.codeId; }
        public void load(Callback callback) { this.callback = callback; }
        public void show() { shows++; if (throwShow) throw new IllegalStateException("SDK show failure"); }
        public AdMetadata metadata(boolean showing) { return new AdMetadata("123",showing ? "ks" : "gdt"); }
        public void close() { closes++; }
    }
    private static final class Scenario {
        final TrackingFixture fixture = new TrackingFixture();
        final Clock clock = new Clock();
        final List<Request> requests = new ArrayList<>();
        final List<String> failures = new ArrayList<>();
        final TabSwitchAdController ads;
        RemoteAdConfig config;
        boolean eligible = true, throwFactory;
        Scenario() throws Exception { this(false); }
        Scenario(boolean restored) throws Exception {
            fixture.ready(); fixture.tracker.init(new JSONObject("{\"config\":{\"event_switch\":1}}"),Map.of(),"/recipe/home");
            configure("interstitial","105011512");
            ads = new TabSwitchAdController(() -> config.tabSwitch(), () -> eligible, slot -> {
                if (throwFactory) throw new IllegalStateException("factory failed");
                var request = new Request(slot); requests.add(request); return request;
            }, new AdTracker(fixture.tracker, () -> clock.now, ignored -> {}), Runnable::run, clock,
                    ignored -> {}, failures::add, restored);
        }
        void configure(String type, String code) throws Exception {
            config = RemoteAdConfig.fromResponse(new JSONObject().put("config",new JSONObject().put("adConfig",new JSONObject()
                    .put("placements",new JSONObject().put("tabSwitch",new JSONObject().put("type",type).put("codeId",code))))));
        }
        Request current() { return requests.get(requests.size()-1); }
        List<Integer> types() throws Exception {
            var result = new ArrayList<Integer>();
            for(var batch:fixture.events) result.add(batch.getJSONObject(0).getInt("eventType"));
            return result;
        }
        JSONObject event(int index) throws Exception { return fixture.events.get(index).getJSONObject(0); }
    }

    @Test public void firstHomePrefetchWaitsForSplashAndBusyTabTriggersAreDropped() throws Exception {
        var s = new Scenario(); s.ads.enterHome(); var request = s.current();
        for(int i=0;i<10;i++) s.ads.tabChanged(); assertEquals(1,s.requests.size());
        request.callback.loaded(); request.callback.ready(); request.callback.ready();
        assertEquals(0,request.shows); // Splash still covers the home content.
        s.ads.tabChanged(); assertEquals(1,s.requests.size());
        s.ads.setPresentationAllowed(true); s.ads.setPresentationAllowed(true); assertEquals(1,request.shows);
        s.ads.tabChanged(); assertEquals(1,s.requests.size());
        request.callback.shown(); request.callback.shown(); request.callback.clicked(); request.callback.clicked();
        s.ads.tabChanged(); assertEquals(1,s.requests.size()); request.callback.closed();
        assertEquals(1,request.closes); assertEquals(List.of(1,2,3,4),s.types());
        assertEquals(6,s.event(1).getInt("advId")); assertEquals(10,s.event(2).getInt("advId"));
        assertEquals("tabSwitch",s.event(3).getString("adPosName")); assertFalse(s.event(3).has("extra"));
        s.clock.advance(60_000); assertEquals(1,s.requests.size());
        s.ads.enterHome(); assertEquals(1,s.requests.size());
        s.ads.tabChanged(); assertEquals(2,s.requests.size()); s.ads.close();
    }
    @Test public void currentAttemptKeepsTypeAndCodeWhileNextTabUsesNewConfiguration() throws Exception {
        var s = new Scenario(); s.ads.enterHome(); var first = s.current();
        s.configure("reward","105010461"); s.ads.tabChanged(); assertEquals(1,s.requests.size());
        assertEquals("interstitial",first.type); assertEquals("105011512",first.code);
        first.callback.loaded(); first.callback.ready(); s.ads.setPresentationAllowed(true);
        first.callback.shown(); first.callback.closed(); s.ads.tabChanged();
        assertEquals("reward",s.current().type); assertEquals("105010461",s.current().code);
        assertNotEquals(s.event(0).getString("exposureId"),s.event(3).getString("exposureId")); s.ads.close();
    }
    @Test public void noRequestsBeforeHomeOrWithoutRiskSdkOrSupportedConfig() throws Exception {
        var s = new Scenario(); s.ads.tabChanged(); assertTrue(s.requests.isEmpty());
        s.eligible = false; s.ads.enterHome(); s.ads.tabChanged(); assertTrue(s.requests.isEmpty());
        s.eligible = true; s.configure("feed","105009592"); s.ads.tabChanged(); assertTrue(s.requests.isEmpty());
        s.configure("reward","105010461"); s.ads.tabChanged(); assertEquals(1,s.requests.size()); s.ads.close();
    }
    @Test public void cachedAdWaitsInBackgroundAndEligibilityIsRecheckedBeforeShowing() throws Exception {
        var s = new Scenario(); s.ads.enterHome(); s.current().callback.ready();
        s.ads.setPresentationAllowed(false); s.clock.advance(60_000); assertEquals(0,s.current().shows);
        s.eligible = false; s.ads.setPresentationAllowed(true); assertEquals(0,s.current().shows); assertEquals(1,s.current().closes);
        assertEquals(List.of(1,2),s.types());
        s.eligible = true; s.ads.tabChanged(); s.current().callback.ready(); assertEquals(1,s.current().shows); s.ads.close();
    }
    @Test public void loadFailureReportsOnlyTwoAndLateCallbacksCannotReviveOldRequest() throws Exception {
        var s = new Scenario(); s.ads.setPresentationAllowed(true); s.ads.enterHome(); var old = s.current();
        old.callback.loadFailed("加载",20005,"no fill");
        assertEquals(List.of(1,2),s.types()); assertEquals(0,s.event(1).getInt("eventResult"));
        s.ads.tabChanged(); old.callback.ready(); old.callback.shown(); old.callback.closed();
        assertEquals(2,s.requests.size()); assertEquals(0,s.current().shows);
        s.current().callback.ready(); assertEquals(1,s.current().shows); assertEquals(1,old.closes); s.ads.close();
    }
    @Test public void loadingTimeoutReleasesBusyAndDoesNotReportFive() throws Exception {
        var s = new Scenario(); s.ads.enterHome(); s.clock.advance(30_000);
        assertEquals(List.of(1,2),s.types()); assertEquals(0,s.event(1).getInt("eventResult"));
        assertEquals(1,s.current().closes); s.ads.tabChanged(); assertEquals(2,s.requests.size()); s.ads.close();
    }
    @Test public void cacheWaitDoesNotTurnIntoPresentationFailure() throws Exception {
        var s = new Scenario(); s.ads.enterHome(); s.current().callback.loaded(); s.clock.advance(30_000);
        assertEquals(List.of(1,2),s.types()); assertEquals(1,s.event(1).getInt("eventResult"));
        assertEquals(1,s.current().closes); s.ads.close();
    }
    @Test public void showWatchdogAndPlaybackFailureAreFiveWithResultZero() throws Exception {
        var s = new Scenario(); s.ads.setPresentationAllowed(true); s.ads.enterHome(); s.current().callback.ready();
        s.clock.advance(10_000); assertEquals(List.of(1,2,5),s.types()); assertEquals(0,s.event(2).getInt("eventResult"));
        s.ads.tabChanged(); s.current().callback.ready(); s.current().callback.shown();
        s.current().callback.fail("播放",-10006,"video error");
        assertEquals(List.of(1,2,5,1,2,3,5),s.types()); assertEquals(10,s.event(6).getInt("advId")); s.ads.close();
    }
    @Test public void restoredHomeDoesNotAutomaticallyRequestAgainButTabStillDoes() throws Exception {
        var s = new Scenario(true); s.ads.enterHome(); assertTrue(s.requests.isEmpty());
        s.ads.tabChanged(); assertEquals(1,s.requests.size()); s.ads.close();
    }
    @Test public void destroyOrNewEntryCancelsPendingAndIgnoresCallbacks() throws Exception {
        var s = new Scenario(); s.ads.enterHome(); var old = s.current(); s.ads.cancel();
        old.callback.ready(); s.ads.setPresentationAllowed(true); assertEquals(0,old.shows);
        s.ads.tabChanged(); var current = s.current(); s.ads.close();
        current.callback.ready(); current.callback.shown(); current.callback.clicked();
        s.ads.tabChanged(); assertEquals(2,s.requests.size()); assertEquals(1,current.closes);
    }
    @Test public void synchronousFactoryOrShowErrorsNeverLeaveControllerBusy() throws Exception {
        var s = new Scenario(); s.throwFactory = true; s.ads.enterHome();
        assertEquals(List.of(1,2),s.types()); s.throwFactory = false; s.ads.tabChanged();
        s.current().throwShow = true; s.current().callback.ready(); s.ads.setPresentationAllowed(true);
        assertEquals(List.of(1,2,1,2,5),s.types()); assertEquals(2,s.failures.size());
        s.ads.tabChanged(); assertEquals(2,s.requests.size()); s.ads.close();
    }
}
