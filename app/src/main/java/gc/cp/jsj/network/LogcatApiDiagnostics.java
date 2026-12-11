package gc.cp.jsj.network;

import gc.cp.jsj.api.ApiEndpoint;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.oaid.OaidResult;

/** Debug-only configuration/event logging, including URLs and wire/decoded data. */
public final class LogcatApiDiagnostics implements ApiDiagnostics {
    public static void logOaidResult(OaidResult result) {
        if (result.successful) AppLog.d(AppLog.Category.OAID, "startup.oaid.status", "success");
        else {
            AppLog.w(AppLog.Category.OAID, "startup.oaid.status", "failed; getconfig will use an empty oaId");
            AppLog.w(AppLog.Category.OAID, "startup.oaid.reason", result.detail);
        }
    }

    @Override
    public void onRequest(ApiEndpoint endpoint, String method, String url, String parameters, String body) {
        String label = label(endpoint);
        if (label == null) return;
        AppLog.Category category = category(endpoint);
        AppLog.d(category, label + " request.method", method);
        AppLog.d(category, label + " request.url", url);
        AppLog.d(category, label + " request.params", parameters);
        if (body != null) AppLog.d(category, label + " request.body", body);
    }

    @Override
    public void onHttpResponse(ApiEndpoint endpoint, int status, String body) {
        String label = label(endpoint);
        if (label == null) return;
        AppLog.d(category(endpoint), label + " response.httpStatus", Integer.toString(status));
        AppLog.d(category(endpoint), label + " response.raw", body);
    }

    @Override
    public void onResult(ApiEndpoint endpoint, Object result) {
        String label = label(endpoint);
        if (label != null) AppLog.d(category(endpoint), label + " response.result", String.valueOf(result));
    }

    @Override
    public void onFailure(ApiEndpoint endpoint, ApiException error) {
        String label = label(endpoint);
        if (label == null) return;
        StringBuilder reason = new StringBuilder(error.kind.name()).append(" code=").append(error.code);
        Throwable cause = error;
        for (int i = 0; cause != null && i < 5; i++, cause = cause.getCause()) {
            reason.append("\n").append(cause.getClass().getSimpleName()).append(": ").append(cause.getMessage());
        }
        AppLog.e(category(endpoint), label + " error", reason.toString());
    }

    private static String label(ApiEndpoint endpoint) {
        if (endpoint == ApiEndpoint.COMMON_CONFIG) return "getconfig";
        if (endpoint == ApiEndpoint.EVENT_TRACKING) return "eventTracking";
        if (endpoint == ApiEndpoint.AD_TRACKING) return "adTracking";
        return null;
    }

    private static AppLog.Category category(ApiEndpoint endpoint) {
        if (endpoint == ApiEndpoint.AD_TRACKING) return AppLog.Category.AD_TRACKING;
        return endpoint == ApiEndpoint.COMMON_CONFIG ? AppLog.Category.CONFIG_API : AppLog.Category.EVENT_API;
    }
}
