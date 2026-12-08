package gc.cp.jsj.launch;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** Stable entry snapshots for deduplication; a new entry never inherits a previous link's fields. */
public final class LaunchParameters {
    private LaunchParameters() {}

    public static Map<String, String> snapshot(Map<String, String> source) {
        Map<String, String> result = new TreeMap<>();
        if (source != null) {
            for (Map.Entry<String, String> entry : source.entrySet()) {
                if (entry.getKey() != null && !entry.getKey().isEmpty()) {
                    result.put(entry.getKey(), entry.getValue() == null ? "" : entry.getValue());
                }
            }
        }
        return Collections.unmodifiableMap(result);
    }
}
