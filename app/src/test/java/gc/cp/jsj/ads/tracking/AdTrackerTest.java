package gc.cp.jsj.ads.tracking;

import gc.cp.jsj.support.TrackingFixture;
import java.util.*;
import java.util.concurrent.Executor;
import org.json.JSONObject;
import org.junit.Test;
import static org.junit.Assert.*;

public class AdTrackerTest {
    private final TrackingFixture fixture;
    private long now;
    private final List<String> failures = new ArrayList<>();
    private final AdTracker tracker;

    public AdTrackerTest() throws Exception {
        fixture = new TrackingFixture(); fixture.ready();
        tracker = new AdTracker(fixture.tracker, () -> now, failures::add);
    }
    private void init(Object enabled, String id, Map<String,String> link) throws Exception {
        fixture.tracker.init(new JSONObject().put("attributionId", id)
                .put("config", new JSONObject().put("event_switch", enabled)), link, "MainActivity");
    }
    private List<Integer> types() throws Exception {
        List<Integer> result = new ArrayList<>();
        for (var batch : fixture.events) result.add(batch.getJSONObject(0).getInt("eventType"));
        return result;
    }
    private JSONObject event(int index) throws Exception { return fixture.events.get(index).getJSONObject(0); }

    @Test public void repeatsAreDeduplicatedIncludingClicksAndAdKeepsItsConfiguredCode() throws Exception {
        Map<String,String> entry = new HashMap<>();
        for (String key : new String[]{"sourceId","adnId","advId","adPos","flowId","adType","scene","appPackage","extra"}) entry.put(key,"link-value");
        init(1,"first-id",entry);
        fixture.tracker.setCurrentPage("/recipe/home");
        var ad = tracker.newRequest("105007996","launchSplash",false);
        ad.requested(); ad.requested(); now=140;
        ad.loaded("123.45"); ad.loaded("123.45"); now=170;
        ad.shown("150"); ad.shown("150"); now=215;
        ad.clicked(); ad.clicked(); ad.close(); ad.clicked(); ad.loaded("999");
        assertEquals(Arrays.asList(1,2,3,4),types());
        assertEquals(140,event(1).getLong("adResponseTime"));
        assertEquals(45,event(3).getLong("adResponseTime"));
        assertEquals(150,event(2).getInt("price"));
        for (int i=0;i<4;i++) {
            JSONObject e=event(i);
            assertEquals("105007996",e.getString("adnCode"));
            assertEquals(event(0).getString("exposureId"),e.getString("exposureId"));
            assertEquals(event(0).getString("sessionId"),e.getString("sessionId"));
            assertEquals("first-id",e.getString("attributionId"));
            assertEquals("/recipe/home",e.getString("pos"));
            assertEquals(6007,e.getInt("appId"));
            for (String key : entry.keySet()) assertFalse(key,e.has(key));
            assertTrue(fixture.trackingUrls.get(i).endsWith("/api/log/adTracking"));
        }
    }

    @Test public void disabledDetailsStillReportShowClickAndOneError() throws Exception {
        init(0,"id",Collections.emptyMap());
        var ad=tracker.newRequest("105011512","homeInterstitial",false);
        ad.requested(); ad.loaded(null); ad.shown(null); ad.clicked(); ad.clicked();
        ad.failed("播放",-10006,"SDK video failure",true); ad.failed("播放",-10006,"duplicate",true);
        assertEquals(Arrays.asList(3,4,5),types());
        assertEquals(0,event(2).getInt("eventResult"));
        assertTrue(event(2).getString("eventReason").contains("code=-10006"));
        assertTrue(event(2).getString("eventReason").contains("SDK video failure"));
        assertFalse(event(2).getString("eventReason").contains("errCode"));
    }

    @Test public void sourceComesFromSdkAndExposureOverridesCandidateWithoutBreakingDeduplication() throws Exception {
        init(1,"id",Map.of("advId","2"));
        var ad=tracker.newRequest("105007996","launchSplash",false);
        ad.requested(); ad.loaded("120"," GDT "); ad.loaded("130","gdt");
        ad.shown("150","ks"); ad.loaded("999","baidu"); ad.shown("999","baidu");
        ad.clicked(); ad.clicked(); ad.source("honor"); ad.failed("播放",9,"failed",true);
        assertEquals(Arrays.asList(1,2,3,4,5),types());
        assertFalse(event(0).has("advId"));
        assertEquals(6,event(1).getInt("advId"));
        for(int i=2;i<5;i++) {
            assertEquals(Integer.valueOf(10),event(i).get("advId"));
            assertEquals(150,event(i).getInt("price"));
        }
    }

    @Test public void unknownSourceDoesNotInheritPhoneBrandLinkOrAnotherAttempt() throws Exception {
        init(1,"id",Map.of("advId","7"));
        var first=tracker.newRequest("123","test",false);
        first.requested(); first.loaded(null,"pangle"); first.shown(null,"custom-unsupported"); first.clicked(); first.close();
        assertEquals(9,event(1).getInt("advId"));
        assertFalse(event(2).has("advId")); assertFalse(event(3).has("advId"));
        var retry=tracker.newRequest("123","test",false);
        retry.requested(); retry.failed("加载",20005,"no ad selected",false);
        assertFalse(event(4).has("advId")); assertFalse(event(5).has("advId"));
    }

    @Test public void disabledDetailsAndEarlyRenderErrorKeepSourceOnRemainingEvents() throws Exception {
        init(0,"id",Collections.emptyMap());
        var ad=tracker.newRequest("123","test",true);
        ad.requested(); ad.loaded(null,"ylh"); ad.shown(null,"ylh"); ad.clicked();
        assertEquals(Arrays.asList(3,4),types());
        assertEquals(6,event(0).getInt("advId")); assertEquals(6,event(1).getInt("advId"));
        var render=tracker.newRequest("456","test",true);
        render.requested(); render.source("baidu"); render.failed("渲染",3,"render failed",true);
        assertEquals(Arrays.asList(3,4,5),types()); assertEquals(7,event(2).getInt("advId"));
    }

    @Test public void loadFailureOnlySettlesResponseAndRejectsLateRenderErrors() throws Exception {
        init(1,"id",Collections.emptyMap());
        var ad=tracker.newRequest("105007996","launchSplash",false);
        ad.requested(); now=8000;
        ad.failed("加载",20005,"ADNs all failed",false); ad.failed("渲染",20005,"late failure",true);
        ad.loaded("10"); ad.shown("10"); ad.clicked();
        assertEquals(Arrays.asList(1,2),types());
        assertEquals(0,event(1).getInt("eventResult"));
        assertEquals(8000,event(1).getLong("adResponseTime"));
        assertTrue(event(1).getString("eventReason").contains("ADNs all failed"));
    }

    @Test public void disabledRequestFailureNeverFallsBackToErrorFive() throws Exception {
        init(0,"id",Collections.emptyMap());
        var ad=tracker.newRequest("123","launchSplash",false);
        ad.requested(); ad.failed("加载",10003,"load timeout",false);
        assertTrue(fixture.events.isEmpty());
    }

    @Test public void renderFailureIsFiveEvenWithoutAnEarlierLoadCallback() throws Exception {
        init(1,"id",Collections.emptyMap());
        var ad=tracker.newRequest("123","launchSplash",false);
        ad.requested(); ad.failed("渲染",3,"render failure",true);
        ad.failed("渲染",3,"duplicate",true);
        assertEquals(Arrays.asList(1,5),types());
        assertEquals(0,event(1).getInt("eventResult"));
    }

    @Test public void presentationFailurePreservesSuccessfulReturn() throws Exception {
        init(1,"id",Collections.emptyMap());
        var ad=tracker.newRequest("123","launchSplash",false);
        ad.requested(); ad.loaded(null); ad.failed("展示",-10003,"show timeout",true);
        assertEquals(Arrays.asList(1,2,5),types());
        assertEquals(1,event(1).getInt("eventResult"));
        assertEquals(0,event(2).getInt("eventResult"));
    }

    @Test public void stringConfigSwitchAndDemoMarkerWorkWithoutLeakingConfigIntoExtra() throws Exception {
        fixture.tracker.init(new JSONObject().put("attributionId","private-id")
                .put("config","{\"event_switch\":1,\"private\":\"config-value\"}"),Collections.emptyMap(),"MainActivity");
        var ad=tracker.newRequest("105010461","rewardVideo",true);
        ad.requested(); ad.loaded(null); ad.shown(null); ad.clicked();
        for (int i=0;i<4;i++) {
            assertEquals("{\"adDemo\":true}",event(i).getString("extra"));
            assertFalse(event(i).getString("extra").contains("private-id"));
        }
    }

    @Test public void laterEntryCannotChangeOldAdsAttributionSwitchOrPageAndRetryGetsNewIds() throws Exception {
        init(1,"first",Collections.singletonMap("channel","first-channel"));
        fixture.tracker.setCurrentPage("first-page");
        var first=tracker.newRequest("123","launchSplash",false); first.requested();
        init(0,"second",Collections.singletonMap("channel","second-channel"));
        fixture.tracker.setCurrentPage("second-page");
        first.loaded(null); first.shown(null); first.clicked();
        for(int i=0;i<4;i++) {
            assertEquals("first",event(i).getString("attributionId"));
            assertEquals("first-channel",event(i).getString("channel"));
            assertEquals("first-page",event(i).getString("pos"));
        }
        var second=tracker.newRequest("123","launchSplash",false);
        second.requested(); second.shown(null); second.clicked();
        assertEquals(Arrays.asList(1,2,3,4,3,4),types());
        assertEquals("second",event(4).getString("attributionId"));
        assertNotEquals(event(0).getString("exposureId"),event(4).getString("exposureId"));
    }

    @Test public void normalCloseAndDisposalDoNotReportErrors() throws Exception {
        init(1,"id",Collections.emptyMap());
        var ad=tracker.newRequest("123","launchSplash",false);
        ad.requested(); ad.loaded(null); ad.shown(null); ad.close(); ad.failed("late",99,"late",true);
        assertEquals(Arrays.asList(1,2,3),types());
        var unused=tracker.newRequest("123","launchSplash",false); unused.close(); unused.requested();
        assertEquals(3,fixture.events.size());
    }

    @Test public void missingInitializationDoesNotBlockAdsOrSendRequests() {
        var ad=tracker.newRequest("123","launchSplash",true);
        ad.requested(); ad.loaded(null); ad.shown(null); ad.clicked(); ad.failed("load",1,"failure",false);
        assertTrue(fixture.events.isEmpty()); assertEquals(1,failures.size());
    }

    @Test public void stalledNetworkDoesNotBlockLifecycleAndCallbacksRetainCapturedPayload() throws Exception {
        List<Runnable> pending=new ArrayList<>();
        TrackingFixture delayed=new TrackingFixture(pending::add); delayed.ready();
        delayed.tracker.init(new JSONObject().put("config",new JSONObject().put("event_switch",1)),Collections.emptyMap(),"MainActivity");
        var ad=new AdTracker(delayed.tracker,()->0,failures::add).newRequest("123","launchSplash",false);
        ad.requested(); ad.loaded(null); ad.shown(null); ad.clicked(); ad.close();
        assertEquals(4,pending.size()); assertTrue(delayed.events.isEmpty());
        pending.forEach(Runnable::run); assertEquals(4,delayed.events.size());
    }

    @Test public void reportingFailureNeverChangesAdStateOrTriggersAnErrorLoop() throws Exception {
        init(1,"id",Collections.emptyMap()); fixture.failEvents=true;
        var ad=tracker.newRequest("123","launchSplash",false);
        ad.requested(); ad.loaded(null); ad.shown(null); ad.clicked(); ad.close();
        assertEquals(Arrays.asList(1,2,3,4),types()); assertEquals(4,failures.size());
    }
    @Test public void previewModeMarksAutomaticAndDemoAdEventsWithoutConfigOrAttributionCopies() throws Exception {
        init(1,"id",Collections.emptyMap());
        var preview=new AdTracker(fixture.tracker,()->0,failures::add,true);
        var launch=preview.newRequest("123","launchSplash",false);
        launch.requested(); launch.loaded(null); launch.shown(null); launch.clicked();
        for(int i=0;i<4;i++) {
            JSONObject extra=new JSONObject(event(i).getString("extra"));
            assertTrue(extra.getBoolean("adPreview")); assertFalse(extra.has("adDemo"));
            assertEquals(1,extra.length());
        }
        var demo=preview.newRequest("456","homeFeed",true); demo.requested();
        JSONObject extra=new JSONObject(event(4).getString("extra"));
        assertTrue(extra.getBoolean("adPreview")); assertTrue(extra.getBoolean("adDemo"));
    }
}
