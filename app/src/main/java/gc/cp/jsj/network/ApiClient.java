package gc.cp.jsj.network;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URLEncoder;
import java.util.Iterator;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;

import gc.cp.jsj.api.ApiEndpoint;
import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.crypto.AesCodec;
import gc.cp.jsj.crypto.BodyEncoding;
import gc.cp.jsj.crypto.GzipCustomCodec;
import gc.cp.jsj.device.DeviceSession;

public final class ApiClient {
    private final ApiEnvironment environment;
    private final DeviceSession device;
    private final RequestHeaders headers;
    private final HttpTransport transport;
    private final AesCodec aes;
    private final GzipCustomCodec gzip;
    private final Executor executor;
    private final ApiResponseParser parser = new ApiResponseParser();
    private final ApiDiagnostics diagnostics;

    public ApiClient(ApiEnvironment environment, DeviceSession device, RequestHeaders headers,
                     HttpTransport transport, AesCodec aes, GzipCustomCodec gzip, Executor executor) {
        this(environment, device, headers, transport, aes, gzip, executor, ApiDiagnostics.NONE);
    }

    public ApiClient(ApiEnvironment environment, DeviceSession device, RequestHeaders headers,
                     HttpTransport transport, AesCodec aes, GzipCustomCodec gzip, Executor executor,
                     ApiDiagnostics diagnostics) {
        this.environment = environment;
        this.device = device;
        this.headers = headers;
        this.transport = transport;
        this.aes = aes;
        this.gzip = gzip;
        this.executor = executor;
        this.diagnostics = diagnostics;
    }

    /** Snapshot caller data before asynchronously waiting for the startup OAID result. */
    public CompletableFuture<Object> request(ApiEndpoint endpoint, Object parameters) {
        if (!(parameters instanceof JSONObject) && !(parameters instanceof JSONArray)) {
            return failed(new IllegalArgumentException("Parameters must be a JSONObject or JSONArray"));
        }
        final String json = parameters.toString();
        return device.deviceId().thenApplyAsync(id -> {
            try {
                return execute(endpoint, json, id);
            } catch (ApiException error) {
                diagnostics.onFailure(endpoint, error);
                throw new CompletionException(error);
            }
        }, executor);
    }

    private Object execute(ApiEndpoint endpoint, String json, String deviceId) throws ApiException {
        try {
            String url = endpoint.url(environment);
            String method = endpoint.method(environment);
            String body = null;
            if ("GET".equals(method)) {
                Object value = Json.parse(json);
                if (!(value instanceof JSONObject)) throw new JSONException("GET parameters must be an object");
                url = appendQuery(url, (JSONObject) value);
            } else {
                BodyEncoding encoding = endpoint.requestEncoding(environment);
                body = encoding == BodyEncoding.PLAIN ? json
                        : new JSONObject().put("data", encode(encoding, json)).toString();
            }
            diagnostics.onRequest(endpoint, method, url, json, body);
            HttpTransport.Response response;
            try {
                response = transport.execute(method, url, headers.create(deviceId), body);
            } catch (IOException error) {
                throw new ApiException(ApiException.Kind.TRANSPORT, "Network request failed", error);
            }
            diagnostics.onHttpResponse(endpoint, response.status, response.body);
            if (response.status < 200 || response.status >= 300) {
                throw new ApiException(ApiException.Kind.HTTP, Integer.toString(response.status),
                        "HTTP " + response.status);
            }
            BodyEncoding responseEncoding = endpoint.responseEncoding(environment);
            Object payload = parser.unwrap(response.body, responseEncoding != BodyEncoding.PLAIN,
                    endpoint.acceptsPlainOk());
            if (responseEncoding == BodyEncoding.PLAIN) {
                diagnostics.onResult(endpoint, payload);
                return payload;
            }
            if (!(payload instanceof String)) throw new JSONException("Encoded response data must be a string");
            String decoded = responseEncoding == BodyEncoding.AES
                    ? aes.decode((String) payload) : gzip.decode((String) payload);
            Object result = Json.parse(decoded);
            diagnostics.onResult(endpoint, result);
            return result;
        } catch (ApiException error) {
            throw error;
        } catch (Exception error) {
            throw new ApiException(ApiException.Kind.PROTOCOL, "Request encoding or response decoding failed", error);
        }
    }

    private String encode(BodyEncoding encoding, String json) throws Exception {
        return encoding == BodyEncoding.AES ? aes.encode(json) : gzip.encode(json);
    }

    private static String appendQuery(String url, JSONObject parameters) throws Exception {
        StringBuilder result = new StringBuilder(url);
        Iterator<String> keys = parameters.keys();
        boolean first = true;
        while (keys.hasNext()) {
            String key = keys.next();
            Object value = parameters.get(key);
            result.append(first ? '?' : '&');
            first = false;
            result.append(URLEncoder.encode(key, "UTF-8")).append('=')
                    .append(URLEncoder.encode(value == JSONObject.NULL ? "" : value.toString(), "UTF-8"));
        }
        return result.toString();
    }

    private static <T> CompletableFuture<T> failed(Exception error) {
        CompletableFuture<T> future = new CompletableFuture<>();
        future.completeExceptionally(error);
        return future;
    }
}
