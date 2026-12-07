package gc.cp.jsj.network;

import gc.cp.jsj.api.ApiEndpoint;

/** Optional request diagnostics. Production builds use NONE. */
public interface ApiDiagnostics {
    ApiDiagnostics NONE = new ApiDiagnostics() {};

    default void onRequest(ApiEndpoint endpoint, String method, String url, String parameters, String body) {}
    default void onHttpResponse(ApiEndpoint endpoint, int status, String body) {}
    default void onResult(ApiEndpoint endpoint, Object result) {}
    default void onFailure(ApiEndpoint endpoint, ApiException error) {}
}
