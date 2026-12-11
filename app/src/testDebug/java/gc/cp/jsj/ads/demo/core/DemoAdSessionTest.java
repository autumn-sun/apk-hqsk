package gc.cp.jsj.ads.demo.core;

import java.util.*;
import org.junit.Test;
import static org.junit.Assert.*;

public final class DemoAdSessionTest {
    private static final class Clock implements DemoAdSession.Scheduler {
        static final class Task { long due; Runnable action; boolean cancelled; }
        long now; final List<Task> tasks = new ArrayList<>();
        @Override public DemoAdSession.Cancellation after(long delay, Runnable action) {
            Task task = new Task(); task.due = now + delay; task.action = action; tasks.add(task); return () -> task.cancelled = true;
        }
        void advance(long delta) {
            now += delta;
            for (Task task : new ArrayList<>(tasks)) if (!task.cancelled && task.due <= now) { task.cancelled = true; task.action.run(); }
        }
    }
    private static final class Request implements DemoAdRequest {
        Callback callback; int loads, shows, closes; boolean throwLoad, throwShow;
        @Override public void load(Callback value) { loads++; callback = value; if (throwLoad) throw new IllegalStateException("vendor load"); }
        @Override public void show() { shows++; if (throwShow) throw new IllegalStateException("vendor show"); }
        @Override public void close() { closes++; }
    }
    private static final class Scenario implements DemoAdSession.Observer {
        final Clock clock = new Clock(); final Request request = new Request();
        final List<String> events = new ArrayList<>(); int failures, code; String reason, stage;
        final DemoAdSession session = new DemoAdSession(request, Runnable::run, clock, this);
        @Override public void status(DemoAdSession.State state, String message) { events.add(state + " " + message); }
        @Override public void failure(String value, int number, String detail) { failures++; stage = value; code = number; reason = detail; }
        void start() { session.start(); session.resume(); }
    }
    @Test public void onlyManualStartRequestsAndRepeatedStartIsIgnored() {
        Scenario s = new Scenario(); assertEquals(0, s.request.loads); s.start(); s.session.start(); assertEquals(1, s.request.loads);
    }
    @Test public void loadedIsNotEnoughAndDuplicateCacheCallbacksPresentOnlyOnce() {
        Scenario s = new Scenario(); s.start(); s.request.callback.loaded(); assertEquals(0, s.request.shows);
        s.request.callback.ready(); s.request.callback.ready(); s.request.callback.loaded(); assertEquals(1, s.request.shows);
    }
    @Test public void aReadyAdWaitsForForegroundThenDoesNotReplayAfterPauseResume() {
        Scenario s = new Scenario(); s.session.start(); s.request.callback.ready(); assertEquals(0, s.request.shows);
        s.session.resume(); assertEquals(1, s.request.shows); s.request.callback.shown(); s.session.pause(); s.session.resume();
        assertEquals(1, s.request.shows);
    }
    @Test public void backgroundDuringLoadingDefersPresentationUntilResume() {
        Scenario s = new Scenario(); s.start(); s.session.pause(); s.request.callback.ready(); s.clock.advance(40_000);
        assertEquals(0, s.request.shows); assertEquals(0, s.failures); s.session.resume(); assertEquals(1, s.request.shows);
    }
    @Test public void shownStateComesOnlyFromActualSdkCallback() {
        Scenario s = new Scenario(); s.start(); s.request.callback.ready(); assertEquals(DemoAdSession.State.SHOW_REQUESTED, s.session.state());
        s.request.callback.shown(); assertEquals(DemoAdSession.State.SHOWING, s.session.state()); s.clock.advance(60_000); assertEquals(0, s.failures);
    }
    @Test public void missingLoadCacheOrRenderCallbackTimesOutWithHonestReason() {
        Scenario s = new Scenario(); s.start(); s.request.callback.loaded(); s.clock.advance(29_999); assertEquals(0, s.failures);
        s.clock.advance(1); assertEquals(-10001, s.code); assertEquals(1, s.request.closes);
        assertTrue(s.reason.contains("SDK 未返回")); s.request.callback.ready(); assertEquals(0, s.request.shows);
    }
    @Test public void missingShowCallbackHasSeparateTimeout() {
        Scenario s = new Scenario(); s.start(); s.request.callback.ready(); s.clock.advance(10_000);
        assertEquals(-10003, s.code); assertEquals("展示", s.stage); assertEquals(1, s.failures);
    }
    @Test public void sdkErrorAndJsonDetailsArePreservedAndLateCallbacksIgnored() {
        Scenario s = new Scenario(); s.start(); String json = "[{\"adn_name\":\"gdt\",\"error_code\":42}]";
        s.request.callback.fail("加载", 40001, json); s.request.callback.ready(); s.request.callback.closed(); s.request.callback.fail("late", 9, "late");
        assertEquals(40001, s.code); assertEquals(json, s.reason); assertEquals(1, s.failures); assertEquals(0, s.request.shows);
        s.session.close(); assertEquals(1, s.request.closes);
    }
    @Test public void closingReleasesOnceAndBlocksEveryLateCallbackAndTimer() {
        Scenario s = new Scenario(); s.start(); s.session.close(); int count = s.events.size();
        s.request.callback.loaded(); s.request.callback.ready(); s.request.callback.shown(); s.request.callback.note("late");
        s.request.callback.fail("late", 1, "late"); s.clock.advance(60_000); s.session.close();
        assertEquals(count, s.events.size()); assertEquals(0, s.failures); assertEquals(1, s.request.closes);
    }
    @Test public void closeCallbackReleasesAndDoesNotTurnIntoTimeout() {
        Scenario s = new Scenario(); s.start(); s.request.callback.ready(); s.request.callback.shown(); s.request.callback.closed();
        s.clock.advance(60_000); assertEquals(DemoAdSession.State.CLOSED, s.session.state()); assertEquals(0, s.failures); assertEquals(1, s.request.closes);
    }
    @Test public void exceptionsInVendorLoadAndShowAreReported() {
        Scenario load = new Scenario(); load.request.throwLoad = true; load.start(); assertTrue(load.reason.contains("vendor load"));
        Scenario show = new Scenario(); show.request.throwShow = true; show.start(); show.request.callback.ready(); assertTrue(show.reason.contains("vendor show"));
    }
    @Test public void emptySdkReasonIsNotInvented() {
        Scenario s = new Scenario(); s.start(); s.request.callback.fail("渲染", 9, null); assertEquals("SDK 未提供具体原因", s.reason);
    }
    private static final class TrackedScenario {
        final gc.cp.jsj.support.TrackingFixture tracking;
        final Clock clock=new Clock();
        final Request request=new Request();
        final DemoAdSession session;
        TrackedScenario() throws Exception {
            tracking=new gc.cp.jsj.support.TrackingFixture(); tracking.ready();
            tracking.tracker.init(new org.json.JSONObject("{\"config\":{\"event_switch\":1}}"),Collections.emptyMap(),"home");
            session=new DemoAdSession(request,Runnable::run,clock,new DemoAdSession.Observer() {
                @Override public void status(DemoAdSession.State state,String message) {}
                @Override public void failure(String stage,int code,String reason) {}
            },new gc.cp.jsj.ads.tracking.AdTracker(tracking.tracker,()->clock.now,ignored->{}).newRequest("123","test",true));
            session.start(); session.resume();
        }
        List<Integer> types() throws Exception {
            List<Integer> result=new ArrayList<>();
            for(var event:tracking.events) result.add(event.getJSONObject(0).getInt("eventType"));
            return result;
        }
    }
    @Test public void requestFailureOnlyReportsTwoAndLateRenderErrorIsIgnored() throws Exception {
        var s=new TrackedScenario();
        s.request.callback.loadFailed("加载",20005,"no fill");
        s.request.callback.rendering(); s.request.callback.fail("渲染",3,"late");
        assertEquals(Arrays.asList(1,2),s.types());
        assertEquals(0,s.tracking.events.get(1).getJSONObject(0).getInt("eventResult"));
    }
    @Test public void renderErrorBeforeLoadCallbackOnlyReportsFive() throws Exception {
        var s=new TrackedScenario();
        s.request.callback.rendering(); s.request.callback.fail("渲染",3,"render error");
        assertEquals(Arrays.asList(1,5),s.types());
    }
    @Test public void loadWatchdogIsTwoAndRenderWatchdogIsFive() throws Exception {
        var load=new TrackedScenario(); load.clock.advance(30_000);
        assertEquals(Arrays.asList(1,2),load.types());
        var render=new TrackedScenario(); render.request.callback.loaded(); render.request.callback.rendering();
        render.clock.advance(30_000);
        assertEquals(Arrays.asList(1,2,5),render.types());
        assertEquals(1,render.tracking.events.get(1).getJSONObject(0).getInt("eventResult"));
    }
    @Test public void waitingForCacheIsNotAPresentationAttempt() throws Exception {
        var s=new TrackedScenario(); s.request.callback.loaded(); s.clock.advance(30_000);
        assertEquals(Arrays.asList(1,2),s.types());
        assertFalse(s.types().contains(5));
    }
    @Test public void showWatchdogReportsFiveAfterSuccessfulReturn() throws Exception {
        var s=new TrackedScenario(); s.request.callback.ready(); s.clock.advance(10_000);
        assertEquals(Arrays.asList(1,2,5),s.types());
        assertEquals(1,s.tracking.events.get(1).getJSONObject(0).getInt("eventResult"));
    }
}
