package gc.cp.jsj.network;

import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.api.ApiEndpoint;
import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.crypto.AesCodec;
import gc.cp.jsj.crypto.GzipCustomCodec;
import gc.cp.jsj.crypto.ProtocolSecrets;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.oaid.OaidResult;
import gc.cp.jsj.startup.StartupConfigLoader;

import static org.junit.Assert.*;

public final class StartupConfigLoaderTest {
    @Test
    public void waitsForOaidThenRequestsTestConfigOnceWithExactParametersAndDiagnostics() throws Exception {
        Scenario scenario = new Scenario(ApiEnvironment.TEST);
        CompletableFuture<Object> result = scenario.loader.start();
        assertFalse(result.isDone());
        assertEquals(0, scenario.calls);
        assertTrue(scenario.events.isEmpty());

        scenario.device.complete(OaidResult.fromIdentifier("actual-oaid-value"));
        assertTrue(((JSONObject) result.get()).getBoolean("ready"));
        assertEquals(1, scenario.calls);
        assertEquals("GET", scenario.method);
        assertTrue(scenario.url.startsWith("http://agg.test.yuyongcompany.com/agg/apiAppTest/config?"));
        String query = URLDecoder.decode(scenario.url.substring(scenario.url.indexOf('?') + 1), "UTF-8");
        assertTrue(query.contains("appId=6007"));
        assertTrue(query.contains("oaId=actual-oaid-value"));
        assertEquals(2, scenario.loggedParameters.length());
        assertEquals(6007, scenario.loggedParameters.getInt("appId"));
        assertEquals("actual-oaid-value", scenario.loggedParameters.getString("oaId"));
        assertEquals("actual-oaid-value", scenario.headers.get("device-id"));
        assertNull(scenario.body);
        assertEquals(java.util.Arrays.asList("request", "http:200", "result"), scenario.events);
        assertSame(result, scenario.loader.start());
        assertEquals(1, scenario.calls);
    }

    @Test
    public void productionConfigUsesAesAndLogsDecodedResponse() throws Exception {
        Scenario scenario = new Scenario(ApiEnvironment.PRODUCTION);
        CompletableFuture<Object> result = scenario.loader.start();
        scenario.device.complete(OaidResult.fromIdentifier("prod-oaid-value"));
        result.get();
        assertEquals("POST", scenario.method);
        assertEquals("http://agg.yuyongcompany.com/agg/api/commonConfig", scenario.url);
        JSONObject parameters = new JSONObject(scenario.aes.decode(new JSONObject(scenario.body).getString("data")));
        assertEquals(6007, parameters.getInt("appId"));
        assertEquals("prod-oaid-value", parameters.getString("oaId"));
        assertTrue(((JSONObject) scenario.loggedResult).getBoolean("ready"));
        assertNotEquals(scenario.loggedResult.toString(), scenario.rawResponse);
    }

    @Test
    public void oaidFailureStillRequestsConfigWithEmptyId() throws Exception {
        Scenario scenario = new Scenario(ApiEnvironment.TEST);
        CompletableFuture<Object> result = scenario.loader.start();
        scenario.device.complete(OaidResult.failure("timeout"));
        result.get();
        assertEquals("", scenario.loggedParameters.getString("oaId"));
        assertEquals("", scenario.headers.get("device-id"));
        assertEquals(1, scenario.calls);
    }

    @Test
    public void failedStartupRequestIsLoggedAndNotAutomaticallyRetried() throws Exception {
        Scenario scenario = new Scenario(ApiEnvironment.TEST);
        scenario.transportError = new IOException("connection refused");
        scenario.device.complete(OaidResult.fromIdentifier("oaid"));
        CompletableFuture<Object> result = scenario.loader.start();
        try { result.get(); fail(); }
        catch (ExecutionException error) { assertTrue(error.getCause() instanceof ApiException); }
        assertEquals(java.util.Arrays.asList("request", "error:TRANSPORT"), scenario.events);
        assertSame(result, scenario.loader.start());
        assertEquals(1, scenario.calls);
    }

    @Test public void publishesAdsBeforeConfigurationConsumersRunAndClearsMissingSlots() throws Exception {
        Scenario scenario = new Scenario(ApiEnvironment.PRODUCTION);
        scenario.responseJson = "{\"config\":{\"adConfig\":{\"placements\":{\"launchSplash\":{\"codeId\":\"105007996\"}}}}}";
        scenario.device.complete(OaidResult.fromIdentifier("oaid"));
        scenario.loader.start().thenAccept(payload -> assertEquals("105007996",
                scenario.adConfig.current().placement("launchSplash", "splash").codeId)).get();
        scenario.responseJson = "{\"config\":{\"1\":\"10000\"}}";
        scenario.loader.start(Map.of("channel", "next")).get();
        assertNull(scenario.adConfig.current().placement("launchSplash", "splash"));
    }

    @Test public void latePreviousEntryCannotOverwriteCurrentAdConfiguration() throws Exception {
        List<Runnable> pending = new ArrayList<>();
        Scenario scenario = new Scenario(ApiEnvironment.TEST, pending::add);
        scenario.device.complete(OaidResult.fromIdentifier("oaid"));
        CompletableFuture<Object> older = scenario.loader.start(Map.of("channel", "old"));
        CompletableFuture<Object> newer = scenario.loader.start(Map.of("channel", "new"));
        scenario.responseJson = "{\"config\":{\"adConfig\":{\"placements\":{\"launchSplash\":{\"codeId\":\"200\"}}}}}";
        pending.get(1).run(); newer.get();
        scenario.responseJson = "{\"config\":{\"adConfig\":{\"placements\":{\"launchSplash\":{\"codeId\":\"100\"}}}}}";
        pending.get(0).run(); older.get();
        assertEquals("200", scenario.adConfig.current().placement("launchSplash", "splash").codeId);
    }

    private static final class Scenario implements ApiDiagnostics {
        final DeviceSession device = new DeviceSession("HONOR", "CLK-AN00");
        final AesCodec aes = new AesCodec(ProtocolSecrets.aesKey());
        final List<String> events = new ArrayList<>();
        final StartupConfigLoader loader;
        int calls;
        String method;
        String url;
        String body;
        Map<String, String> headers;
        JSONObject loggedParameters;
        Object loggedResult;
        String rawResponse;
        IOException transportError;
        final gc.cp.jsj.ads.config.AdConfigStore adConfig = new gc.cp.jsj.ads.config.AdConfigStore();
        String responseJson = "{\"ready\":true,\"name\":\"简食记\"}";

        Scenario(ApiEnvironment env) { this(env, Runnable::run); }

        Scenario(ApiEnvironment env, java.util.concurrent.Executor executor) {
            HttpTransport transport = (method, url, headers, body) -> {
                calls++;
                this.method = method;
                this.url = url;
                this.headers = headers;
                this.body = body;
                if (transportError != null) throw transportError;
                try {
                    String json = responseJson;
                    Object payload = env == ApiEnvironment.PRODUCTION ? aes.encode(json) : new JSONObject(json);
                    return new HttpTransport.Response(200, new JSONObject().put("code", 0).put("data", payload).toString());
                } catch (Exception error) { throw new IOException(error); }
            };
            ApiClient client = new ApiClient(env, device,
                    new RequestHeaders(6007, "1.00.07", ProtocolSecrets.authorizationSuffix(), device), transport,
                    aes, new GzipCustomCodec(ProtocolSecrets.alphabet()), executor, this);
            loader = new StartupConfigLoader(device, new AggApi(client), 6007, adConfig);
        }

        @Override
        public void onRequest(ApiEndpoint endpoint, String method, String url, String parameters, String body) {
            assertEquals(ApiEndpoint.COMMON_CONFIG, endpoint);
            events.add("request");
            try { loggedParameters = new JSONObject(parameters); }
            catch (Exception error) { throw new AssertionError(error); }
        }

        @Override
        public void onHttpResponse(ApiEndpoint endpoint, int status, String body) {
            events.add("http:" + status);
            rawResponse = body;
        }

        @Override
        public void onResult(ApiEndpoint endpoint, Object result) {
            events.add("result");
            loggedResult = result;
        }

        @Override
        public void onFailure(ApiEndpoint endpoint, ApiException error) {
            events.add("error:" + error.kind);
        }
    }
}
