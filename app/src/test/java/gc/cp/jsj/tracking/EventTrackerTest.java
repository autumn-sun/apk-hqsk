package gc.cp.jsj.tracking;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import gc.cp.jsj.support.TrackingFixture;

import static org.junit.Assert.*;

public final class EventTrackerTest {
    @Test
    public void serverAttributionAndNativeIdentityOverrideUntrustedLinkFields() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        Map<String, String> launch = new HashMap<>();
        launch.put("appId", "9999");
        launch.put("brand", "fake-brand");
        launch.put("oaid", "fake-id");
        launch.put("attributionId", "link-id");
        launch.put("attribution_id", "snake-case-id");
        launch.put("channel", "test-channel");
        launch.put("extra", "untrusted-extra");
        JSONObject config = new JSONObject().put("attributionId", "server-id").put("campaignId", 123);
        EventTracker.Session session = fixture.tracker.createSession(config, launch, "MainActivity");
        fixture.tracker.activate(session);
        config.put("attributionId", "mutated-config");
        launch.put("channel", "mutated-channel");
        JSONObject base = fixture.tracker.initBaseParam();
        assertEquals(6007, base.getInt("appId"));
        assertEquals("honor", base.getString("brand"));
        assertEquals("real-test-oaid", base.getString("oaid"));
        assertEquals("server-id", base.getString("adverClickId"));
        assertEquals("server-id", base.getString("attributionId"));
        assertEquals("123", base.getString("campaignId"));
        assertEquals("test-channel", base.getString("channel"));
        assertFalse(base.has("attribution_id"));
        assertFalse(base.has("extra"));
        base.put("channel", "consumer-mutation");
        assertEquals("test-channel", fixture.tracker.initBaseParam().getString("channel"));
    }

    @Test
    public void genericEntryBatchesEventsWithFreshTimesAndNoAutomaticAdEvents() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.tracker.activate(fixture.tracker.createSession(new JSONObject(), Collections.emptyMap(), "MainActivity"));
        assertTrue(fixture.events.isEmpty());
        JSONArray events = new JSONArray().put(new JSONObject().put("event", "custom-action").put("pos", "detail"))
                .put(new JSONObject().put("event", "other-action").put("eventResult", "1"));
        fixture.tracker.eventTrack(events).get();
        assertEquals(1, fixture.events.size());
        JSONArray sent = fixture.events.get(0);
        assertEquals(2, sent.length());
        assertEquals("detail", sent.getJSONObject(0).getString("pos"));
        assertEquals("custom-action", sent.getJSONObject(0).getString("event"));
        assertFalse(sent.getJSONObject(0).has("extra"));
        assertTrue(sent.getJSONObject(0).getLong("clientTime") > 0);
        assertEquals(sent.getJSONObject(0).getString("singleStart"), sent.getJSONObject(1).getString("singleStart"));
    }

    @Test
    public void jrttFallbackAddsCampaignMetadataButNeverFabricatesAttribution() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        Map<String, String> launch = new HashMap<>();
        launch.put("media", "jrtt");
        launch.put("attributionId", "link-only-id");
        launch.put("project_id", "project-1");
        launch.put("promotion_name", "推广计划");
        launch.put("cid", "__CID__");
        JSONObject base = fixture.tracker.baseParameters(fixture.tracker.createSession(new JSONObject(), launch, "MainActivity"));
        assertEquals("", base.getString("adverClickId"));
        assertEquals("project-1", base.getString("planId"));
        assertEquals("project-1", base.getString("planKey"));
        assertEquals("推广计划", base.getString("campaignName"));
        assertEquals("", base.getString("creativeId"));
        assertFalse(base.has("project_id"));
    }

    @Test
    public void frozenSessionKeepsOldEventAttributionAfterNewInitialization() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        EventTracker.Session first = fixture.tracker.createSession(new JSONObject().put("attributionId", "first-id"),
                Collections.singletonMap("channel", "first-channel"), "MainActivity");
        EventTracker.Session second = fixture.tracker.createSession(new JSONObject().put("attributionId", "second-id"),
                Collections.singletonMap("channel", "second-channel"), "MainActivity");
        fixture.tracker.activate(second);
        fixture.tracker.eventTrack(first, new JSONObject().put("event", "first-event")).get();
        assertEquals("first-id", fixture.events.get(0).getJSONObject(0).getString("adverClickId"));
        assertEquals("first-channel", fixture.events.get(0).getJSONObject(0).getString("channel"));
        assertEquals("second-channel", fixture.tracker.initBaseParam().getString("channel"));
    }

    @Test
    public void resolvedSourceOverridesLinkAndOsVersionRemainsTextInEveryEvent() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        Map<String, String> link = new HashMap<>();
        link.put("packageName", "com.forged.sender");
        link.put("versionCode", "99999");
        EventTracker.Session first = fixture.tracker.createSession(new JSONObject(), link, "MainActivity", "com.real.sender");
        EventTracker.Session second = fixture.tracker.createSession(new JSONObject(), link, "MainActivity", "");
        fixture.tracker.activate(second);
        fixture.tracker.eventTrack(first, new JSONObject().put("event", "first-source")).get();
        fixture.tracker.eventTrack(new JSONObject().put("event", "unknown-source")).get();
        JSONObject sent = fixture.events.get(0).getJSONObject(0);
        assertEquals("com.real.sender", sent.getString("packageName"));
        assertTrue(sent.get("versionCode") instanceof String);
        assertEquals("Android 15", sent.getString("versionCode"));
        assertEquals("", fixture.events.get(1).getJSONObject(0).getString("packageName"));
    }

    @Test
    public void genericEventsUseCurrentPageWhileRoundReportsKeepTheirEntryPage() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        EventTracker.Session session = fixture.tracker.init(new JSONObject(), Collections.emptyMap(), "MainActivity");
        fixture.tracker.setCurrentPage("/recipe/detail.html");
        fixture.tracker.eventTrack(new JSONObject().put("event", "detail-action")).get();
        fixture.tracker.eventTrack(session, new JSONObject().put("event", "round-result")).get();
        assertEquals("/recipe/detail.html", fixture.events.get(0).getJSONObject(0).getString("pos"));
        assertEquals("MainActivity", fixture.events.get(1).getJSONObject(0).getString("pos"));
    }

    @Test
    public void uninitializedOrInvalidEventsDoNotMakeNetworkRequests() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        try {
            fixture.tracker.eventTrack(new JSONObject().put("event", "too-early"));
            fail("must initialize first");
        } catch (IllegalStateException expected) { /* expected */ }
        fixture.tracker.activate(fixture.tracker.createSession(new JSONObject(), Collections.emptyMap(), "MainActivity"));
        assertTrue(fixture.tracker.eventTrack(new JSONObject()).isCompletedExceptionally());
        assertTrue(fixture.tracker.eventTrack(new JSONArray()).isCompletedExceptionally());
        assertTrue(fixture.events.isEmpty());
    }
}
