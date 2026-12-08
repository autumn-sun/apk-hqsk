package gc.cp.jsj.startup;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.Collections;
import java.util.Map;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.launch.LaunchParameters;

/** Reuse the latest entry request; changed entry parameters fetch fresh configuration. */
public final class StartupConfigLoader {
    private final DeviceSession device;
    private final AggApi api;
    private final int appId;
    private CompletableFuture<Object> request;
    private Map<String, String> entry;

    public StartupConfigLoader(DeviceSession device, AggApi api, int appId) {
        this.device = device;
        this.api = api;
        this.appId = appId;
    }

    public CompletableFuture<Object> start() { return start(Collections.emptyMap()); }

    public synchronized CompletableFuture<Object> start(Map<String, String> launchParameters) {
        Map<String, String> snapshot = LaunchParameters.snapshot(launchParameters);
        if (request == null || !snapshot.equals(entry)) {
            entry = snapshot;
            request = device.deviceId().thenCompose(oaid -> {
                try {
                    JSONObject parameters = new JSONObject(snapshot);
                    parameters.remove("appid");
                    parameters.remove("oaid");
                    parameters.put("appId", appId).put("oaId", oaid);
                    return api.getconfig(parameters);
                } catch (JSONException error) {
                    throw new CompletionException(error);
                }
            });
        }
        return request;
    }
}
