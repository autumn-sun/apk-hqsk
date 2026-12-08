package gc.cp.jsj.tracking;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Map;

/** Server attribution wins over incoming links. Mirrors the reference's jrtt metadata fallback. */
public final class AttributionParameters {
    private AttributionParameters() {}

    public static String text(JSONObject object, String key) {
        return normalize(object.opt(key));
    }

    public static String normalize(Object value) {
        if (!(value instanceof String) && !(value instanceof Number)) return "";
        String text = value.toString().trim();
        return text.matches("(?i)^__[A-Z0-9_]+__$") ? "" : text;
    }

    public static JSONObject resolve(JSONObject config, Map<String, String> launch) throws JSONException {
        JSONObject result = new JSONObject();
        for (String name : new String[]{"attributionId", "campaignName", "campaignId", "planName",
                "creativeId", "planId", "unionSite", "planKey"}) {
            result.put(name, text(config, name));
        }
        if ("jrtt".equals(launch.get("media")) && text(config, "attributionId").isEmpty()) {
            String[][] mapping = {{"campaignName", "promotion_name"}, {"campaignId", "promotion_id"},
                    {"planName", "project_name"}, {"creativeId", "cid"}, {"planId", "project_id"},
                    {"planKey", "project_id"}, {"unionSite", "union_site"}};
            JSONObject raw = new JSONObject(launch);
            for (String[] field : mapping) result.put(field[0], text(raw, field[1]));
        }
        return result;
    }
}
