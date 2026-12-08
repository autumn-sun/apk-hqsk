package gc.cp.jsj.risk;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

import gc.cp.jsj.attribution.AttributionRepository;
import gc.cp.jsj.attribution.AttributionSelection;
import gc.cp.jsj.launch.LaunchParameters;
import gc.cp.jsj.launch.LaunchSourceResolver;
import gc.cp.jsj.startup.StartupConfigLoader;
import gc.cp.jsj.tracking.EventTracker;

/** Configuration -> frozen tracking context -> ordered checks -> one event per entry round. */
public final class RiskController {
    public volatile RiskState result = RiskState.initial();
    private final StartupConfigLoader loader;
    private final EventTracker tracker;
    private final RiskEngine engine;
    private final AttributionRepository attribution;
    private final Executor executor;
    private final RiskDiagnostics diagnostics;
    private Map<String, String> activeEntry;
    private String activeSourcePackage = "";
    private CompletableFuture<RiskDecision> activeRequest;
    private long generation;

    public RiskController(StartupConfigLoader loader, EventTracker tracker, RiskEngine engine,
                          AttributionRepository attribution, Executor executor, RiskDiagnostics diagnostics) {
        this.loader = loader;
        this.tracker = tracker;
        this.engine = engine;
        this.attribution = attribution;
        this.executor = executor;
        this.diagnostics = diagnostics;
    }

    public CompletableFuture<RiskDecision> start(Map<String, String> entryParameters) {
        return start(entryParameters, "");
    }

    public synchronized CompletableFuture<RiskDecision> start(Map<String, String> entryParameters, String sourcePackage) {
        Map<String, String> entry = LaunchParameters.snapshot(entryParameters);
        String source = LaunchSourceResolver.normalizePackage(sourcePackage);
        if (activeRequest != null && entry.equals(activeEntry) && source.equals(activeSourcePackage)) return activeRequest;
        activeEntry = entry;
        activeSourcePackage = source;
        long round = ++generation;
        long startedAt = System.currentTimeMillis();
        activeRequest = new CompletableFuture<>();
        CompletableFuture<RiskDecision> request = activeRequest;
        publish(RiskState.checking(round));
        loader.start(entry).handleAsync((payload, error) -> runRound(round, startedAt, entry, source, payload, error), executor)
                .whenComplete((decision, error) -> {
                    if (error == null) request.complete(decision);
                    else {
                        RiskDecision failure = RiskDecision.fail("PIPELINE_ERROR", RiskEngine.describe(error));
                        publish(RiskState.completed(round, failure, RiskState.Reporting.FAILED, RiskEngine.describe(error)));
                        request.complete(failure);
                    }
                });
        return request;
    }

    private RiskDecision runRound(long round, long startedAt, Map<String, String> entry,
                                  String sourcePackage, Object payload, Throwable error) {
        JSONObject config = payload instanceof JSONObject ? (JSONObject) payload : new JSONObject();
        RiskDecision failure = error != null
                ? RiskDecision.fail("CONFIG_ERROR", "万能配置请求失败：" + RiskEngine.describe(error))
                : payload instanceof JSONObject ? null
                : RiskDecision.fail("CONFIG_INVALID", "万能配置不是 JSON 对象");
        EventTracker.Session session = null;
        AttributionSelection selection = null;
        try {
            // Copy even a successful response: consumers must not mutate this round's config.
            config = new JSONObject(config.toString());
            synchronized (this) {
                // Serialize the generation check with cache writes so late responses cannot roll back storage.
                selection = attribution.resolve(config, failure == null && round == generation);
            }
            config.put("attributionId", selection.id);
            diagnostics.onAttributionResolved(round, selection);
            session = tracker.createSession(config, entry, "MainActivity", sourcePackage);
            synchronized (this) {
                if (round == generation) tracker.activate(session);
            }
            diagnostics.onTrackingInitialized(round, tracker.baseParameters(session));
            RiskDecision decision = (failure != null ? failure : engine.evaluate(config))
                    .withAttribution(selection.id, selection.fromLocal());
            publish(RiskState.completed(round, decision, RiskState.Reporting.PENDING, ""));
            report(round, startedAt, decision, session);
            return decision;
        } catch (Exception unexpected) {
            RiskDecision decision = RiskDecision.fail("PIPELINE_ERROR", "风控执行异常：" + RiskEngine.describe(unexpected));
            if (selection != null) decision = decision.withAttribution(selection.id, selection.fromLocal());
            publish(RiskState.completed(round, decision, session == null
                    ? RiskState.Reporting.FAILED : RiskState.Reporting.PENDING,
                    session == null ? RiskEngine.describe(unexpected) : ""));
            if (session != null) report(round, startedAt, decision, session);
            return decision;
        }
    }

    private void report(long round, long startedAt, RiskDecision decision, EventTracker.Session session) {
        try {
            long now = System.currentTimeMillis();
            JSONObject event = new JSONObject().put("event", EventTracker.RISK_CONTROL)
                    .put("eventResult", decision.passed ? "1" : "0")
                    .put("eventReason", new JSONArray().put(decision.reason).toString())
                    .put("clientTime", now).put("ut", Math.max(0L, now - startedAt));
            if (!decision.matchedPackage.isEmpty()) event.put("appPackage", decision.matchedPackage);
            tracker.eventTrack(session, event).whenComplete((response, error) -> publish(RiskState.completed(round,
                    decision, error == null ? RiskState.Reporting.SUCCEEDED : RiskState.Reporting.FAILED,
                    error == null ? "" : RiskEngine.describe(error))));
        } catch (JSONException | RuntimeException error) {
            publish(RiskState.completed(round, decision, RiskState.Reporting.FAILED, RiskEngine.describe(error)));
        }
    }

    private synchronized void publish(RiskState next) {
        if (next.round != generation) return;
        result = next;
        diagnostics.onState(next);
    }
}
