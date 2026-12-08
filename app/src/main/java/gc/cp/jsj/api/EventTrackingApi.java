package gc.cp.jsj.api;

import org.json.JSONArray;
import java.util.concurrent.CompletableFuture;
import gc.cp.jsj.network.ApiClient;

/** Explicit batch reporting only; constructing services never sends tracking events. */
public final class EventTrackingApi {
    private final ApiClient client;

    public EventTrackingApi(ApiClient client) { this.client = client; }

    public CompletableFuture<Object> reqAdTracking(JSONArray events) {
        return client.request(ApiEndpoint.AD_TRACKING, events);
    }

    public CompletableFuture<Object> reqEventTracking(JSONArray events) {
        return client.request(ApiEndpoint.EVENT_TRACKING, events);
    }
}
