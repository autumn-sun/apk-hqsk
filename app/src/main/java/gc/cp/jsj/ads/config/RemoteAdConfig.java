package gc.cp.jsj.ads.config;

import org.json.JSONObject;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Immutable advertisement settings from the configurable JSON at getconfig.config.adConfig. */
public final class RemoteAdConfig {
    public static final RemoteAdConfig EMPTY = new RemoteAdConfig(false, Collections.emptyMap());
    public final boolean enabled;
    private final Map<String, Placement> placements;

    public static final class Placement {
        public final String codeId, type;
        public final boolean enabled;
        private Placement(JSONObject value) {
            codeId = value.optString("codeId", "").trim();
            type = value.optString("type", "").trim();
            enabled = flag(value, "enabled");
        }
    }

    private RemoteAdConfig(boolean enabled, Map<String, Placement> placements) {
        this.enabled = enabled;
        this.placements = Collections.unmodifiableMap(new LinkedHashMap<>(placements));
    }

    /** Read-only configured entries, including disabled ones for diagnostic UIs. */
    public Map<String, Placement> placements() { return placements; }

    public Placement placement(String scene, String expectedType) {
        Placement value = placements.get(scene);
        return enabled && value != null && value.enabled && value.codeId.matches("[0-9]+")
                && (value.type.isEmpty() || expectedType.equals(value.type)) ? value : null;
    }

    /** This business scene must explicitly choose one supported full-screen format. */
    public Placement tabSwitch() {
        Placement value = placements.get("tabSwitch");
        return enabled && value != null && value.enabled && value.codeId.matches("[0-9]+")
                && ("interstitial".equals(value.type) || "reward".equals(value.type)) ? value : null;
    }

    public static RemoteAdConfig fromResponse(Object response) {
        if (!(response instanceof JSONObject payload)) return EMPTY;
        JSONObject config = object(payload.opt("config"));
        JSONObject ads = config == null ? null : object(config.opt("adConfig"));
        if (ads == null) return EMPTY;
        JSONObject slots = object(ads.opt("placements"));
        Map<String, Placement> placements = new LinkedHashMap<>();
        if (slots != null) {
            for (java.util.Iterator<String> keys = slots.keys(); keys.hasNext();) {
                String name = keys.next();
                JSONObject value = object(slots.opt(name));
                if (value != null) placements.put(name, new Placement(value));
            }
        }
        return new RemoteAdConfig(flag(ads, "enabled"), placements);
    }

    private static boolean flag(JSONObject value, String key) {
        if (!value.has(key)) return true;
        Object flag = value.opt(key);
        return Boolean.TRUE.equals(flag) || "true".equals(flag) || "1".equals(flag)
                || flag instanceof Number && ((Number) flag).doubleValue() == 1d;
    }

    private static JSONObject object(Object value) {
        if (value instanceof JSONObject json) return json;
        if (value instanceof String text) {
            try { return new JSONObject(text); } catch (org.json.JSONException ignored) { return null; }
        }
        return null;
    }
}
