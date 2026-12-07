package gc.cp.jsj.network;

import android.util.Log;

import gc.cp.jsj.api.ApiEndpoint;
import gc.cp.jsj.oaid.OaidResult;

/** Debug-only getconfig logging, including the actual URL and both wire and decoded data. */
public final class LogcatApiDiagnostics implements ApiDiagnostics {
    public static final String TAG = "JsjApi";
    private static final int CHUNK_CHARACTERS = 1000;

    public static void logOaidResult(OaidResult result) {
        print(result.successful ? Log.DEBUG : Log.WARN, "startup.oaid.status",
                result.successful ? "success" : "failed; getconfig will use an empty oaId");
        if (!result.successful) print(Log.WARN, "startup.oaid.reason", result.detail);
    }

    @Override
    public void onRequest(ApiEndpoint endpoint, String method, String url, String parameters, String body) {
        if (endpoint != ApiEndpoint.COMMON_CONFIG) return;
        print(Log.DEBUG, "getconfig request.method", method);
        print(Log.DEBUG, "getconfig request.url", url);
        print(Log.DEBUG, "getconfig request.params", parameters);
        if (body != null) print(Log.DEBUG, "getconfig request.body", body);
    }

    @Override
    public void onHttpResponse(ApiEndpoint endpoint, int status, String body) {
        if (endpoint != ApiEndpoint.COMMON_CONFIG) return;
        print(Log.DEBUG, "getconfig response.httpStatus", Integer.toString(status));
        print(Log.DEBUG, "getconfig response.raw", body);
    }

    @Override
    public void onResult(ApiEndpoint endpoint, Object result) {
        if (endpoint == ApiEndpoint.COMMON_CONFIG) {
            print(Log.DEBUG, "getconfig response.result", String.valueOf(result));
        }
    }

    @Override
    public void onFailure(ApiEndpoint endpoint, ApiException error) {
        if (endpoint != ApiEndpoint.COMMON_CONFIG) return;
        StringBuilder reason = new StringBuilder(error.kind.name()).append(" code=").append(error.code);
        Throwable cause = error;
        for (int i = 0; cause != null && i < 5; i++, cause = cause.getCause()) {
            reason.append("\n").append(cause.getClass().getSimpleName()).append(": ").append(cause.getMessage());
        }
        print(Log.ERROR, "getconfig error", reason.toString());
    }

    private static void print(int priority, String label, String value) {
        String text = String.valueOf(value);
        if (text.isEmpty()) {
            Log.println(priority, TAG, label + " = ");
            return;
        }
        int part = 1;
        for (int start = 0; start < text.length(); part++) {
            int end = Math.min(start + CHUNK_CHARACTERS, text.length());
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) end--;
            // Each chunk fits Logcat's byte limit even for Chinese text; preserve surrogate pairs.
            Log.println(priority, TAG, label + " [" + part + "] = " + text.substring(start, end));
            start = end;
        }
    }
}
