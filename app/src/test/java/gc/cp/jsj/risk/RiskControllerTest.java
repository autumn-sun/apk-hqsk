package gc.cp.jsj.risk;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import gc.cp.jsj.support.TrackingFixture;
import gc.cp.jsj.tracking.EventTracker;

import static org.junit.Assert.*;

public final class RiskControllerTest {
    @Test
    public void waitsForOaidThenConfigThenInitializesTrackingBeforeCheckingAndReporting() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        RiskEngine.DeviceChecks checks = new RiskEngine.DeviceChecks() {
            @Override public SimObservation sim() {
                fixture.trace.add("sim");
                return new SimObservation(SimObservation.Status.PRESENT, "ready");
            }
            @Override public boolean isPackageInstalled(String name) { return false; }
        };
        RiskController risk = controller(fixture, checks, new RiskDiagnostics() {
            @Override public void onTrackingInitialized(long round, JSONObject base) { fixture.trace.add("init"); }
        });
        Map<String, String> entry = new HashMap<>();
        entry.put("channel", "original");
        entry.put("appId", "9999");
        entry.put("oaId", "fake-oaid");
        CompletableFuture<RiskDecision> result = risk.start(entry);
        entry.put("channel", "mutated-after-start");
        assertEquals(RiskState.Status.CHECKING, risk.result.status);
        assertNull(risk.result.passed);
        assertTrue(fixture.trace.isEmpty());
        assertFalse(result.isDone());
        fixture.ready();
        assertTrue(result.get().passed);
        assertEquals(Arrays.asList("config", "init", "sim", "event"), fixture.trace);
        assertEquals("original", fixture.configRequests.get(0).getString("channel"));
        assertEquals("6007", fixture.configRequests.get(0).getString("appId"));
        assertEquals("real-test-oaid", fixture.configRequests.get(0).getString("oaId"));
        assertEquals(Boolean.TRUE, risk.result.passed);
        assertEquals(RiskState.Reporting.SUCCEEDED, risk.result.reporting);
        JSONObject event = fixture.events.get(0).getJSONObject(0);
        assertEquals(EventTracker.RISK_CONTROL, event.getString("event"));
        assertEquals("1", event.getString("eventResult"));
        assertEquals(risk.result.decision.reason, new JSONArray(event.getString("eventReason")).getString(0));
    }

    @Test
    public void savedAttributionIsUsedByRiskAndTrackingWhenNextResponseHasNoId() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        RiskController risk = controller(fixture, new RiskEngineTest.Checks(), RiskDiagnostics.NONE);
        assertTrue(risk.start(Collections.singletonMap("channel", "first")).get().passed);
        assertEquals("server-id", fixture.attributionStore.value);
        fixture.defaultConfig = new JSONObject().put("ip", 1);
        RiskDecision local = risk.start(Collections.singletonMap("channel", "next")).get();
        assertTrue(local.passed);
        assertTrue(local.usedLocalAttribution);
        assertEquals("server-id", local.attributionId);
        JSONObject event = fixture.events.get(1).getJSONObject(0);
        assertEquals("server-id", event.getString("attributionId"));
        assertEquals("server-id", event.getString("adverClickId"));
        assertEquals("server-id", new JSONObject(event.getString("extra")).getString("attributionId"));
        assertTrue(event.getString("eventReason").contains("本次使用本地 attributionId=server-id"));
        assertEquals("1", event.getString("eventResult"));
        assertFalse(((JSONObject) fixture.defaultConfig).has("attributionId"));
    }

    @Test
    public void newAttributionIsCachedEvenIfAnotherRiskCheckRejectsThisRound() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.attributionStore.value = "old-id";
        fixture.defaultConfig = new JSONObject().put("attributionId", "new-id").put("ip", 0);
        RiskController risk = controller(fixture, new RiskEngineTest.Checks(), RiskDiagnostics.NONE);
        RiskDecision first = risk.start(Collections.singletonMap("channel", "new")).get();
        assertEquals("IP_REJECTED", first.code);
        assertFalse(first.usedLocalAttribution);
        assertEquals("new-id", fixture.attributionStore.value);
        fixture.defaultConfig = new JSONObject().put("ip", 1);
        assertTrue(risk.start(Collections.singletonMap("channel", "fallback")).get().passed);
        assertEquals("new-id", risk.result.decision.attributionId);
        assertTrue(risk.result.decision.usedLocalAttribution);
    }

    @Test
    public void serverAndCachedBlacklistsCannotFallBackToPreviousSuccessOrWhitelist() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.attributionStore.value = "old-success";
        fixture.defaultConfig = new JSONObject().put("attributionId", "test-fail").put("isDebugWhite", true);
        RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
        RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
        RiskDecision server = risk.start(Collections.singletonMap("channel", "server-black")).get();
        assertEquals("BLACKLIST", server.code);
        assertEquals("test-fail", fixture.attributionStore.value);
        fixture.defaultConfig = new JSONObject().put("isDebugWhite", true);
        RiskDecision local = risk.start(Collections.singletonMap("channel", "local-black")).get();
        assertEquals("BLACKLIST", local.code);
        assertTrue(local.usedLocalAttribution);
        assertEquals(0, checks.simCalls);
        assertEquals("0", fixture.events.get(1).getJSONObject(0).getString("eventResult"));
        fixture.defaultConfig = new JSONObject().put("attributionId", "new-success").put("ip", 1);
        assertTrue(risk.start(Collections.singletonMap("channel", "recovered")).get().passed);
        assertEquals("new-success", fixture.attributionStore.value);
        assertFalse(risk.result.decision.usedLocalAttribution);
    }

    @Test
    public void localAttributionNeverSkipsIpSimOrPackageChecks() throws Exception {
        for (String failure : Arrays.asList("IP_REJECTED", "ROBOT_NO_SIM", "RISK_PACKAGE_INSTALLED")) {
            TrackingFixture fixture = new TrackingFixture();
            fixture.ready();
            fixture.attributionStore.value = "local-id";
            fixture.defaultConfig = new JSONObject().put("ip", failure.equals("IP_REJECTED") ? 0 : 1);
            RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
            if (failure.equals("ROBOT_NO_SIM")) checks.sim = new SimObservation(SimObservation.Status.ABSENT, "all absent");
            if (failure.equals("RISK_PACKAGE_INSTALLED")) checks.installed = RiskPackages.ALL.get(0);
            RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
            RiskDecision decision = risk.start(Collections.emptyMap()).get();
            assertEquals(failure, decision.code);
            assertFalse(decision.passed);
            assertTrue(decision.usedLocalAttribution);
            assertEquals("0", fixture.events.get(0).getJSONObject(0).getString("eventResult"));
        }
    }

    @Test
    public void localAttributionOnWhitelistIsAlsoExplicitlyReported() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.attributionStore.value = "saved-white-id";
        fixture.defaultConfig = new JSONObject().put("isDebugWhite", true);
        RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
        RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
        assertTrue(risk.start(Collections.emptyMap()).get().passed);
        assertEquals("WHITELIST", risk.result.decision.code);
        assertEquals(0, checks.simCalls);
        assertTrue(fixture.events.get(0).getJSONObject(0).getString("eventReason")
                .contains("本次使用本地 attributionId=saved-white-id"));
    }

    @Test
    public void configFailureWithCachedAttributionStillFailsAndPreservesTheCache() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.failConfig = true;
        fixture.attributionStore.value = "local-id";
        RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
        RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
        RiskDecision decision = risk.start(Collections.emptyMap()).get();
        assertEquals("CONFIG_ERROR", decision.code);
        assertFalse(decision.passed);
        assertTrue(decision.usedLocalAttribution);
        assertEquals(0, fixture.attributionStore.writes);
        assertEquals(0, checks.simCalls);
        assertEquals("local-id", fixture.events.get(0).getJSONObject(0).getString("adverClickId"));
    }

    @Test
    public void missingAttributionReportsReadableReasonAndPlainOkAcknowledgesReporting() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.defaultConfig = new JSONObject().put("ip", 1);
        fixture.eventAcknowledgement = "ok";
        RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
        RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
        RiskDecision decision = risk.start(Collections.singletonMap("channel", "test-channel")).get();
        assertFalse(decision.passed);
        assertEquals("ATTRIBUTION_MISSING", decision.code);
        assertEquals(RiskState.Reporting.SUCCEEDED, risk.result.reporting);
        assertEquals(Boolean.FALSE, risk.result.passed);
        assertEquals("", risk.result.reportingError);
        assertEquals(0, checks.simCalls);
        JSONObject event = fixture.events.get(0).getJSONObject(0);
        assertEquals("0", event.getString("eventResult"));
        assertEquals("没有归因：attributionId 无有效值", new JSONArray(event.getString("eventReason")).getString(0));
        assertFalse(event.getString("eventReason").contains("ATTRIBUTION_MISSING"));
        assertTrue(event.getLong("ut") >= 0);
    }

    @Test
    public void blackAndWhiteListsReportImmediatelyWithoutSimOrPackageQueries() throws Exception {
        for (boolean black : new boolean[]{false, true}) {
            TrackingFixture fixture = new TrackingFixture();
            fixture.ready();
            fixture.defaultConfig = new JSONObject().put("isDebugWhite", true)
                    .put("attributionId", black ? "test-fail" : "");
            RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
            RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
            assertEquals(!black, risk.start(Collections.emptyMap()).get().passed);
            assertEquals(0, checks.simCalls);
            assertTrue(checks.packages.isEmpty());
            assertEquals(1, fixture.events.size());
            assertEquals(black ? "0" : "1", fixture.events.get(0).getJSONObject(0).getString("eventResult"));
        }
    }

    @Test
    public void identicalParametersReuseRoundChangedParametersRefreshAndDoNotInheritOldFields() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        RiskController risk = controller(fixture, new RiskEngineTest.Checks(), RiskDiagnostics.NONE);
        Map<String, String> first = new HashMap<>();
        first.put("channel", "one");
        first.put("media", "jrtt");
        CompletableFuture<RiskDecision> initial = risk.start(first);
        assertSame(initial, risk.start(new HashMap<>(first)));
        risk.start(Collections.singletonMap("channel", "two")).get();
        assertEquals(2, fixture.configRequests.size());
        assertEquals(2, fixture.events.size());
        assertFalse(fixture.configRequests.get(1).has("media"));
        assertEquals("", fixture.tracker.initBaseParam().getString("media"));
        assertEquals(2, risk.result.round);
        assertEquals(fixture.events.get(0).getJSONObject(0).getString("singleStart"),
                fixture.events.get(1).getJSONObject(0).getString("singleStart"));
    }

    @Test
    public void lateOldConfigCannotOverwriteLatestDecisionOrMixReportAttribution() throws Exception {
        ManualExecutor network = new ManualExecutor();
        TrackingFixture fixture = new TrackingFixture(network);
        fixture.ready();
        fixture.configByChannel.put("old", new JSONObject().put("attributionId", "test-fail"));
        fixture.configByChannel.put("new", new JSONObject().put("attributionId", "new-server-id").put("ip", 1));
        RiskController risk = controller(fixture, new RiskEngineTest.Checks(), RiskDiagnostics.NONE);
        CompletableFuture<RiskDecision> old = risk.start(Collections.singletonMap("channel", "old"), "com.old.sender");
        CompletableFuture<RiskDecision> current = risk.start(Collections.singletonMap("channel", "new"), "com.new.sender");
        network.runAt(1); // New config returns before old config.
        assertTrue(current.get().passed);
        assertEquals(2, risk.result.round);
        network.runAt(0);
        assertFalse(old.get().passed);
        assertEquals("new-server-id", fixture.attributionStore.value);
        assertEquals(1, fixture.attributionStore.writes);
        assertEquals(Boolean.TRUE, risk.result.passed);
        assertEquals("new", fixture.tracker.initBaseParam().getString("channel"));
        while (!network.tasks.isEmpty()) network.runAt(0);
        assertEquals(RiskState.Reporting.SUCCEEDED, risk.result.reporting);
        assertEquals(2, fixture.events.size());
        for (JSONArray batch : fixture.events) {
            JSONObject event = batch.getJSONObject(0);
            boolean isOld = "old".equals(event.getString("channel"));
            assertEquals(isOld ? "test-fail" : "new-server-id", event.getString("adverClickId"));
            assertEquals(isOld ? "0" : "1", event.getString("eventResult"));
            assertEquals(isOld ? "com.old.sender" : "com.new.sender", event.getString("packageName"));
        }
    }

    @Test
    public void changedSourceStartsFreshTrackingContextButReusesUnchangedConfigRequest() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        RiskController risk = controller(fixture, new RiskEngineTest.Checks(), RiskDiagnostics.NONE);
        Map<String, String> entry = Collections.singletonMap("channel", "same-link");
        CompletableFuture<RiskDecision> first = risk.start(entry, "com.first.sender");
        assertSame(first, risk.start(entry, "com.first.sender"));
        risk.start(entry, "").get();
        assertEquals(1, fixture.configRequests.size());
        assertEquals(2, fixture.events.size());
        assertEquals("com.first.sender", fixture.events.get(0).getJSONObject(0).getString("packageName"));
        assertEquals("", fixture.events.get(1).getJSONObject(0).getString("packageName"));
        assertEquals("", fixture.tracker.initBaseParam().getString("packageName"));
    }

    @Test
    public void configurationFailureStillReportsFailureWithoutDoingDeviceChecks() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.failConfig = true;
        RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
        RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
        assertEquals("CONFIG_ERROR", risk.start(Collections.singletonMap("channel", "broken")).get().code);
        assertEquals(Boolean.FALSE, risk.result.passed);
        assertEquals(0, checks.simCalls);
        assertEquals("0", fixture.events.get(0).getJSONObject(0).getString("eventResult"));
        assertEquals(RiskState.Reporting.SUCCEEDED, risk.result.reporting);
    }

    @Test
    public void reportingFailureDoesNotChangePassedDecisionOrAutomaticallyRetry() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.failEvents = true;
        RiskController risk = controller(fixture, new RiskEngineTest.Checks(), RiskDiagnostics.NONE);
        CompletableFuture<RiskDecision> first = risk.start(Collections.emptyMap());
        assertTrue(first.get().passed);
        assertEquals(Boolean.TRUE, risk.result.passed);
        assertEquals(RiskState.Reporting.FAILED, risk.result.reporting);
        assertTrue(risk.result.reportingError.contains("synthetic reporting failure"));
        assertSame(first, risk.start(Collections.emptyMap()));
        assertEquals(1, fixture.events.size());
    }

    @Test
    public void invalidConfigAndUntrustedLinkAttributionDoNotBypassServerDecision() throws Exception {
        TrackingFixture fixture = new TrackingFixture();
        fixture.ready();
        fixture.defaultConfig = new JSONObject().put("ip", 1);
        RiskEngineTest.Checks checks = new RiskEngineTest.Checks();
        RiskController risk = controller(fixture, checks, RiskDiagnostics.NONE);
        assertEquals("ATTRIBUTION_MISSING", risk.start(Collections.singletonMap("attributionId", "link-id")).get().code);
        assertEquals(0, checks.simCalls);
        fixture.defaultConfig = new JSONArray();
        assertEquals("CONFIG_INVALID", risk.start(Collections.singletonMap("channel", "invalid-json-shape")).get().code);
        assertEquals(2, fixture.events.size());
    }

    private static RiskController controller(TrackingFixture fixture, RiskEngine.DeviceChecks checks, RiskDiagnostics diagnostics) {
        return new RiskController(fixture.loader, fixture.tracker, new RiskEngine(checks, RiskPolicy.defaults()),
                fixture.attribution, Runnable::run, diagnostics);
    }

    private static final class ManualExecutor implements Executor {
        final List<Runnable> tasks = new ArrayList<>();
        @Override public void execute(Runnable action) { tasks.add(action); }
        void runAt(int index) { tasks.remove(index).run(); }
    }
}
