package gc.cp.jsj.launch;

import android.content.Intent;
import android.net.Uri;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.logging.AppLog;

/** Receives the selected app's scheme links without triggering navigation or network requests. */
public final class SchemeLaunchHandler {
    private Map<String, List<String>> parameters = Collections.emptyMap();

    public Map<String, List<String>> parameters() {
        return parameters;
    }

    public boolean hasChannel() {
        // Presence is intentional: both ?channel=test and ?channel= qualify.
        return parameters.containsKey("channel");
    }

    public Map<String, String> firstValues() {
        Map<String, String> values = new LinkedHashMap<>();
        for (Map.Entry<String, List<String>> entry : parameters.entrySet()) {
            values.put(entry.getKey(), entry.getValue().isEmpty() ? "" : entry.getValue().get(0));
        }
        return LaunchParameters.snapshot(values);
    }

    public void handle(Intent intent) {
        parameters = Collections.emptyMap();
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return;
        Uri uri = intent.getData();
        if (uri == null || !uri.isHierarchical()
                || !BuildConfig.APP_SCHEME.equals(uri.getScheme()) || !"open".equals(uri.getHost())) return;

        try {
            Map<String, List<String>> parsed = new LinkedHashMap<>();
            for (String name : uri.getQueryParameterNames()) {
                parsed.put(name, Collections.unmodifiableList(
                        new ArrayList<>(uri.getQueryParameters(name))));
            }
            parameters = Collections.unmodifiableMap(parsed);
            if (BuildConfig.DEBUG) {
                AppLog.d(AppLog.Category.SCHEME, "scheme.uri", uri.toString());
                AppLog.d(AppLog.Category.SCHEME, "scheme.params", new JSONObject(parameters).toString());
            }
        } catch (IllegalArgumentException | UnsupportedOperationException error) {
            AppLog.w(AppLog.Category.SCHEME, "scheme.parse", "解析失败", error);
        }
    }
}
