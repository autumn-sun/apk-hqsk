package gc.cp.jsj.network;

import android.content.SharedPreferences;
import org.json.JSONObject;
import org.junit.Test;
import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.cache.AdnConfigRepository;
import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.crypto.AesCodec;
import gc.cp.jsj.crypto.GzipCustomCodec;
import gc.cp.jsj.crypto.ProtocolSecrets;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.oaid.OaidResult;

import static org.junit.Assert.*;

public final class AdnCacheTest {
    @Test
    public void cacheSeparatesEnvironmentAndParametersAndRefreshesValidData() throws Exception {
        Map<String, Object> entries = new HashMap<>();
        SharedPreferences storage = memoryPreferences(entries);
        AtomicInteger calls = new AtomicInteger();
        JSONObject parameters = new JSONObject().put("appId", 6007);
        AdnConfigRepository test = repository(storage, ApiEnvironment.TEST, calls, Runnable::run);
        assertEquals(1, ((JSONObject) test.getAdnConfig(parameters).get()).getInt("generation"));
        // A valid cache returns its previous value even when an immediate background refresh succeeds.
        assertEquals(1, ((JSONObject) test.getAdnConfig(parameters).get()).getInt("generation"));
        assertEquals(2, calls.get());
        AdnConfigRepository prod = repository(storage, ApiEnvironment.PRODUCTION, calls, Runnable::run);
        assertEquals(3, ((JSONObject) prod.getAdnConfig(parameters).get()).getInt("generation"));
        assertEquals(4, ((JSONObject) test.getAdnConfig(new JSONObject().put("appId", 6007).put("x", 1))
                .get()).getInt("generation"));
        // Expired entries must await the new network value, rather than return stale data.
        for (String key : entries.keySet()) {
            if (key.endsWith(":time")) entries.put(key, 1L);
        }
        assertEquals(5, ((JSONObject) test.getAdnConfig(parameters).get()).getInt("generation"));
    }

    @Test
    public void concurrentCacheMissesShareOneNetworkRequest() throws Exception {
        AtomicInteger calls = new AtomicInteger();
        java.util.List<Runnable> jobs = new java.util.ArrayList<>();
        AdnConfigRepository repository = repository(memoryPreferences(new HashMap<>()),
                ApiEnvironment.TEST, calls, jobs::add);
        JSONObject params = new JSONObject().put("appId", 6007);
        java.util.concurrent.CompletableFuture<Object> first = repository.getAdnConfig(params);
        java.util.concurrent.CompletableFuture<Object> second = repository.getAdnConfig(params);
        assertEquals(1, jobs.size());
        assertFalse(first.isDone());
        jobs.get(0).run();
        assertEquals(first.get().toString(), second.get().toString());
        assertEquals(1, calls.get());
    }

    private static AdnConfigRepository repository(SharedPreferences storage, ApiEnvironment env,
                                                  AtomicInteger calls, Executor executor) {
        DeviceSession device = new DeviceSession("HONOR", "LOCAL_TEST");
        device.complete(OaidResult.failure("use empty id"));
        GzipCustomCodec gzip = new GzipCustomCodec(ProtocolSecrets.alphabet());
        HttpTransport transport = (method, url, headers, body) -> {
            try {
                JSONObject payload = new JSONObject().put("generation", calls.incrementAndGet());
                Object data = env == ApiEnvironment.PRODUCTION ? gzip.encode(payload.toString()) : payload;
                return new HttpTransport.Response(200, new JSONObject().put("code", 0).put("data", data).toString());
            } catch (Exception error) { throw new java.io.IOException(error); }
        };
        ApiClient client = new ApiClient(env, device, new RequestHeaders(6007, "1.00.07",
                ProtocolSecrets.authorizationSuffix(), device), transport,
                new AesCodec(ProtocolSecrets.aesKey()), gzip, executor);
        return new AdnConfigRepository(storage, new AggApi(client), env, 6007, device.brand);
    }

    /** In-memory implementation of the Android storage boundary, without an emulator or Android runtime. */
    private static SharedPreferences memoryPreferences(Map<String, Object> entries) {
        SharedPreferences.Editor editor = (SharedPreferences.Editor) Proxy.newProxyInstance(
                SharedPreferences.Editor.class.getClassLoader(), new Class[]{SharedPreferences.Editor.class},
                (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "putString": case "putLong": entries.put((String) args[0], args[1]); return proxy;
                        case "apply": return null;
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
        return (SharedPreferences) Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),
                new Class[]{SharedPreferences.class}, (proxy, method, args) -> {
                    switch (method.getName()) {
                        case "edit": return editor;
                        case "getString": case "getLong": return entries.getOrDefault(args[0], args[1]);
                        default: throw new UnsupportedOperationException(method.getName());
                    }
                });
    }
}
