package gc.cp.jsj.startup;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.device.DeviceSession;

/** Once per process: OAID completion (or failure with empty id) -> getconfig. */
public final class StartupConfigLoader {
    private final DeviceSession device;
    private final AggApi api;
    private final int appId;
    private CompletableFuture<Object> request;

    public StartupConfigLoader(DeviceSession device, AggApi api, int appId) {
        this.device = device;
        this.api = api;
        this.appId = appId;
    }

    public synchronized CompletableFuture<Object> start() {
        if (request == null) {
            request = device.deviceId().thenCompose(oaid -> {
                try {
                    JSONObject parameters = new JSONObject().put("appId", appId).put("oaId", oaid);
                    return api.getconfig(parameters);
                } catch (JSONException error) {
                    throw new CompletionException(error);
                }
            });
        }
        return request;
    }
}
