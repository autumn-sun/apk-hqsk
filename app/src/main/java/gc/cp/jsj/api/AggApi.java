package gc.cp.jsj.api;

import org.json.JSONObject;
import java.util.concurrent.CompletableFuture;
import gc.cp.jsj.network.ApiClient;

/** Business parameters are supplied by the caller, including appId/oaId and ad position names. */
public final class AggApi {
    private final ApiClient client;

    public AggApi(ApiClient client) { this.client = client; }

    public CompletableFuture<Object> getAdnConfig(JSONObject parameters) {
        return client.request(ApiEndpoint.ADN_CONFIG, parameters);
    }

    public CompletableFuture<Object> getconfig(JSONObject parameters) {
        return client.request(ApiEndpoint.COMMON_CONFIG, parameters);
    }

    public CompletableFuture<Object> getadInfoList(JSONObject parameters) {
        return client.request(ApiEndpoint.AD_INFO_LIST, parameters);
    }
}
