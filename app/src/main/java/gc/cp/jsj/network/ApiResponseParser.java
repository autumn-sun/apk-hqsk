package gc.cp.jsj.network;

import org.json.JSONException;
import org.json.JSONObject;

/** Unwrap the shared backend envelope. Business failures must not look like successful strings. */
public final class ApiResponseParser {
    public Object unwrap(String body) throws ApiException {
        return unwrap(body, false);
    }

    public Object unwrap(String body, boolean allowRawEncoded) throws ApiException {
        return unwrap(body, allowRawEncoded, false);
    }

    public Object unwrap(String body, boolean allowRawEncoded, boolean allowPlainOk) throws ApiException {
        // Only explicitly opted-in collectors accept this response; other endpoints retain strict parsing.
        if (allowPlainOk && body != null && "ok".equals(body.trim())) return "ok";
        Object parsed;
        try {
            parsed = Json.parse(body);
        } catch (JSONException error) {
            if (allowRawEncoded && body != null && !body.trim().isEmpty()
                    && !body.trim().startsWith("{") && !body.trim().startsWith("[")) return body;
            throw new ApiException(ApiException.Kind.PROTOCOL, "Response is not valid JSON", error);
        }
        if (!(parsed instanceof JSONObject)) {
            if (allowRawEncoded && parsed instanceof String) return parsed;
            throw new ApiException(ApiException.Kind.PROTOCOL, "", "Response envelope must be an object");
        }
        JSONObject envelope = (JSONObject) parsed;
        if (envelope.has("status")) {
            Object status = envelope.opt("status");
            // Boolean status and numeric 0/1 are supported; never use JavaScript truthiness.
            boolean successful = Boolean.TRUE.equals(status)
                    || status instanceof Number && ((Number) status).intValue() == 1;
            if (!successful) {
                throw new ApiException(ApiException.Kind.BUSINESS, String.valueOf(status),
                        message(envelope, "message", "msg"));
            }
            Object content = envelope.opt("content");
            return nullIfJsonNull(content == null || content == JSONObject.NULL ? envelope.opt("data") : content);
        }
        if (envelope.has("code")) {
            if (!"0".equals(String.valueOf(envelope.opt("code")))) {
                throw new ApiException(ApiException.Kind.BUSINESS, String.valueOf(envelope.opt("code")),
                        message(envelope, "msg", "message"));
            }
            return nullIfJsonNull(envelope.opt("data"));
        }
        throw new ApiException(ApiException.Kind.PROTOCOL, "", "Response envelope is missing status/code");
    }

    private static Object nullIfJsonNull(Object value) {
        return value == JSONObject.NULL ? null : value;
    }

    private static String message(JSONObject envelope, String primary, String fallback) {
        String value = envelope.optString(primary, "");
        return value.isEmpty() ? envelope.optString(fallback, "Backend request failed") : value;
    }
}
