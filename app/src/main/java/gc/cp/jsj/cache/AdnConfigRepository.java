package gc.cp.jsj.cache;

import android.content.SharedPreferences;

import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.network.Json;

/** ADN config only: valid cached data is returned immediately and refreshed in the background. */
public final class AdnConfigRepository {
    private static final long TTL_MS = 24 * 60 * 60 * 1000L;
    private final SharedPreferences storage;
    private final AggApi api;
    private final String keyPrefix;
    private final Map<String, CompletableFuture<Object>> inFlight = new HashMap<>();

    public AdnConfigRepository(SharedPreferences storage, AggApi api, ApiEnvironment environment,
                               int appId, String brand) {
        this.storage = storage;
        this.api = api;
        keyPrefix = environment.name() + ":" + appId + ":" + brand + ":";
    }

    public CompletableFuture<Object> getAdnConfig(JSONObject parameters) {
        final JSONObject snapshot;
        try {
            snapshot = new JSONObject(parameters.toString());
        } catch (Exception error) {
            CompletableFuture<Object> result = new CompletableFuture<>();
            result.completeExceptionally(error);
            return result;
        }
        String key = keyPrefix + hash(snapshot.toString());
        try {
            long age = System.currentTimeMillis() - storage.getLong(key + ":time", 0);
            String value = storage.getString(key, null);
            if (value != null && age >= 0 && age < TTL_MS) {
                Object cached = ((JSONObject) Json.parse(value)).get("payload");
                refresh(key, snapshot);
                return CompletableFuture.completedFuture(cached);
            }
        } catch (Exception ignored) {
            // A corrupt cache must not prevent a network request.
        }
        return refresh(key, snapshot);
    }

    private synchronized CompletableFuture<Object> refresh(String key, JSONObject parameters) {
        CompletableFuture<Object> existing = inFlight.get(key);
        if (existing != null) return existing;
        CompletableFuture<Object> request = api.getAdnConfig(parameters);
        inFlight.put(key, request);
        return request.whenComplete((payload, error) -> {
            try {
                if (error == null && payload != null && payload != JSONObject.NULL) {
                    storage.edit().putString(key, new JSONObject().put("payload", payload).toString())
                            .putLong(key + ":time", System.currentTimeMillis()).apply();
                }
            } catch (Exception ignored) {
                // Cache write failure must not turn a successful network response into a failure.
            } finally {
                synchronized (AdnConfigRepository.this) {
                    inFlight.remove(key);
                }
            }
        });
    }

    private static String hash(String text) {
        try {
            byte[] bytes = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(64);
            for (byte b : bytes) {
                hex.append(Character.forDigit((b & 255) >>> 4, 16));
                hex.append(Character.forDigit(b & 15, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
