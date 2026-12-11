package gc.cp.jsj.tracking;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.LongSupplier;

import gc.cp.jsj.api.EventTrackingApi;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.launch.LaunchSourceResolver;

/** Shared identity and frozen entry sessions for explicit event and advertisement reports. */
public final class EventTracker {
    public static final String RISK_CONTROL = "riskControl-ad";
    private final DeviceSession device;
    private final EventTrackingApi api;
    private final String identity;
    private final LongSupplier clock;
    private final String singleStart;
    private volatile Session active;
    private volatile String currentPage = "MainActivity";

    /** Frozen round context prevents a late report from acquiring another link's attribution. */
    public static final class Session {
        private final String base;
        public final Object eventSwitch;

        private Session(JSONObject base, Object eventSwitch) {
            this.base = base.toString();
            this.eventSwitch = eventSwitch == JSONObject.NULL ? null : eventSwitch;
        }
    }

    public EventTracker(DeviceSession device, EventTrackingApi api, JSONObject identity) {
        this(device, api, identity, System::currentTimeMillis);
    }

    public EventTracker(DeviceSession device, EventTrackingApi api, JSONObject identity, LongSupplier clock) {
        this.device = device;
        this.api = api;
        this.identity = identity.toString();
        this.clock = clock;
        singleStart = clock.getAsLong() + "-" + UUID.randomUUID();
    }

    public Session createSession(JSONObject config, Map<String, String> launch, String page) throws JSONException {
        return createSession(config, launch, page, "");
    }

    public Session createSession(JSONObject config, Map<String, String> launch, String page,
                                 String sourcePackage) throws JSONException {
        JSONObject base = new JSONObject(launch);
        // Snake-case link aliases must not take precedence over server attribution on the backend.
        for (String alias : new String[]{"attribution_id", "campaign_name", "campaign_id", "plan_name",
                "creative_id", "plan_id", "plan_key", "union_site", "project_id", "project_name",
                "promotion_id", "promotion_name"}) base.remove(alias);
        merge(base, new JSONObject(identity));
        base.put("packageName", LaunchSourceResolver.normalizePackage(sourcePackage));
        JSONObject attribution = AttributionParameters.resolve(config, launch);
        merge(base, attribution);
        base.put("adverClickId", attribution.getString("attributionId"));
        base.remove("extra");
        base.put("channel", launch.getOrDefault("channel", ""));
        base.put("media", launch.getOrDefault("media", ""));
        base.put("oaid", device.deviceId().getNow(""));
        base.put("singleStart", singleStart);
        base.put("pos", page);
        JSONObject options = object(config.opt("config"));
        JSONObject common = object(config.opt("commonConfig"));
        Object eventSwitch = options != null && options.has("event_switch") ? options.opt("event_switch")
                : common == null ? null : common.opt("event_switch");
        return new Session(base, eventSwitch);
    }

    public void activate(Session session) { active = session; }

    /** One advertisement keeps its original entry and page even after another Scheme entry. */
    public Session captureSession() throws JSONException {
        Session session = active;
        return session == null ? null : new Session(new JSONObject(session.base).put("pos", currentPage), session.eventSwitch);
    }

    public CompletableFuture<Object> adTrack(Session session, JSONObject event) {
        try {
            JSONObject payload = baseParameters(session);
            // Only the per-ad SDK snapshot may supply advId; Scheme parameters are not ad metadata.
            payload.remove("advId");
            merge(payload, event);
            // These business mappings are intentionally not part of the Android ad contract yet.
            for (String key : new String[]{"event", "sourceId", "adnId", "adPos", "flowId", "adType", "scene", "appPackage"}) {
                payload.remove(key);
            }
            return api.reqAdTracking(new JSONArray().put(payload));
        } catch (JSONException error) {
            CompletableFuture<Object> failed = new CompletableFuture<>();
            failed.completeExceptionally(error);
            return failed;
        }
    }

    public Session init(JSONObject config, Map<String, String> launch, String page) throws JSONException {
        Session session = createSession(config, launch, page);
        activate(session);
        setCurrentPage(page);
        return session;
    }

    public void setCurrentPage(String page) {
        if (page != null && !page.isEmpty()) currentPage = page;
    }

    public JSONObject initBaseParam() throws JSONException {
        return baseParameters(requireSession()).put("pos", currentPage);
    }

    public JSONObject baseParameters(Session session) throws JSONException {
        long now = clock.getAsLong();
        return new JSONObject(session.base).put("startTs", now).put("endTs", now).put("clientTime", now);
    }

    public CompletableFuture<Object> eventTrack(JSONObject event) {
        return eventTrack(requireSession(), new JSONArray().put(event), true);
    }

    public CompletableFuture<Object> eventTrack(JSONArray events) {
        return eventTrack(requireSession(), events, true);
    }

    public CompletableFuture<Object> eventTrack(Session session, JSONObject event) {
        return eventTrack(session, new JSONArray().put(event));
    }

    public CompletableFuture<Object> eventTrack(Session session, JSONArray events) {
        return eventTrack(session, events, false);
    }

    private CompletableFuture<Object> eventTrack(Session session, JSONArray events, boolean useCurrentPage) {
        try {
            String page = currentPage;
            // Match tracker.js: event payloads override base fields, and submission is always a batch.
            JSONArray payload = new JSONArray();
            for (int i = 0; i < events.length(); i++) {
                JSONObject event = events.getJSONObject(i);
                if (event.optString("event", "").trim().isEmpty()) {
                    throw new JSONException("Event name is required");
                }
                JSONObject merged = baseParameters(session);
                if (useCurrentPage) merged.put("pos", page);
                merge(merged, event);
                payload.put(merged);
            }
            if (payload.length() == 0) throw new JSONException("Event batch is empty");
            return api.reqEventTracking(payload);
        } catch (JSONException error) {
            CompletableFuture<Object> failed = new CompletableFuture<>();
            failed.completeExceptionally(error);
            return failed;
        }
    }

    private Session requireSession() {
        Session session = active;
        if (session == null) throw new IllegalStateException("Initialize tracking after getconfig first");
        return session;
    }

    private static void merge(JSONObject target, JSONObject source) throws JSONException {
        Iterator<String> keys = source.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            target.put(key, source.get(key));
        }
    }

    private static JSONObject object(Object value) {
        if (value instanceof JSONObject json) return json;
        if (value instanceof String text) {
            try { return new JSONObject(text); } catch (JSONException ignored) { return null; }
        }
        return null;
    }
}
