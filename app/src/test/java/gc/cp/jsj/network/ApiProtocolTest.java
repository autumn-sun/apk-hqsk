package gc.cp.jsj.network;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.api.ApiEndpoint;
import gc.cp.jsj.api.EventTrackingApi;
import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.crypto.AesCodec;
import gc.cp.jsj.crypto.BodyEncoding;
import gc.cp.jsj.crypto.GzipCustomCodec;
import gc.cp.jsj.crypto.ProtocolSecrets;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.oaid.OaidResult;

import static org.junit.Assert.*;

public final class ApiProtocolTest {
    private final AesCodec aes = new AesCodec(ProtocolSecrets.aesKey());
    private final GzipCustomCodec gzip = new GzipCustomCodec(ProtocolSecrets.alphabet());

    @Test
    public void decryptsIndependentJavascriptAesAndGzipFixtures() throws Exception {
        try (InputStream input = getClass().getResourceAsStream("/crypto-reference.json")) {
            assertNotNull(input);
            JSONObject fixture = new JSONObject(new String(input.readAllBytes(), StandardCharsets.UTF_8));
            assertEquals(fixture.getString("json"), aes.decode(fixture.getString("aes")));
            assertEquals(fixture.getString("json"), gzip.decode(fixture.getString("gzip")));
        }
    }

    @Test
    public void encodesUnicodeArraysAndRandomizesAesIv() throws Exception {
        String json = "[{\"appId\":6007,\"value\":\"简食记😀 空格&=\"}]";
        String first = aes.encode(json);
        assertEquals(json, aes.decode(first));
        assertNotEquals(first, aes.encode(json));
        assertTrue(first.substring(first.length() - 16).matches("[A-Za-z]{16}"));
        assertEquals(json, gzip.decode(gzip.encode(json)));
    }

    @Test
    public void allTenContractsUseExpectedHostsMethodsAndCodecs() throws Exception {
        String[] testPaths = {"agg/apiApp/adnConfig", "agg/apiAppTest/config", "agg/adPosTest/adInfoList", "api/log/adTracking", "api/log/eventTracking"};
        String[] prodPaths = {"agg/apiCompress/adnConfig", "agg/api/commonConfig", "agg/adPos/adList", "api/log/adCompressTracking", "api/log/eventCompressTracking"};
        for (ApiEnvironment env : ApiEnvironment.values()) {
            int index = 0;
            for (ApiEndpoint endpoint : ApiEndpoint.values()) {
                FakeTransport transport = new FakeTransport();
                DeviceSession device = readyDevice("oaid-test");
                ApiClient client = client(env, device, transport);
                String responseJson = "{\"message\":\"响应中文😀\"}";
                BodyEncoding responseEncoding = endpoint.responseEncoding(env);
                Object responseData = responseEncoding == BodyEncoding.PLAIN ? new JSONObject(responseJson)
                        : responseEncoding == BodyEncoding.AES ? aes.encode(responseJson) : gzip.encode(responseJson);
                transport.response = new HttpTransport.Response(200,
                        new JSONObject().put("code", 0).put("data", responseData).toString());
                JSONObject parameters = new JSONObject().put("appId", 6007).put("q", "简食记 &=😀");
                Object input = endpoint == ApiEndpoint.AD_TRACKING || endpoint == ApiEndpoint.EVENT_TRACKING
                        ? new JSONArray().put(parameters) : parameters;
                Object result;
                AggApi agg = new AggApi(client);
                switch (endpoint) {
                    case ADN_CONFIG: result = agg.getAdnConfig(parameters).get(); break;
                    case COMMON_CONFIG: result = agg.getconfig(parameters).get(); break;
                    case AD_INFO_LIST: result = agg.getadInfoList(parameters).get(); break;
                    case EVENT_TRACKING: result = new EventTrackingApi(client).reqEventTracking((JSONArray) input).get(); break;
                    default: result = new EventTrackingApi(client).reqAdTracking((JSONArray) input).get();
                }
                assertEquals("响应中文😀", ((JSONObject) result).getString("message"));
                String host = index >= 3 ? env.trackingHost : env.aggHost;
                String path = env == ApiEnvironment.TEST ? testPaths[index] : prodPaths[index];
                assertEquals(host + path, transport.url.split("\\?")[0]);
                assertEquals(env == ApiEnvironment.TEST && index < 2 ? "GET" : "POST", transport.method);
                assertEquals("6007", transport.headers.get("appid"));
                assertEquals("honor", transport.headers.get("brand"));
                assertEquals("oaid-test", transport.headers.get("device-id"));
                assertEquals("1.00.07", transport.headers.get("appversion"));
                assertEquals("CLK-AN00", transport.headers.get("model"));
                assertEquals("application/json", transport.headers.get("Content-Type"));
                assertEquals(expectedAuth("oaid-test"), transport.headers.get("authorization"));
                if ("GET".equals(transport.method)) {
                    assertNull(transport.body);
                    assertTrue(transport.url.contains("q=%E7%AE%80%E9%A3%9F%E8%AE%B0+%26%3D%F0%9F%98%80"));
                } else if (env == ApiEnvironment.TEST) {
                    assertEquals(input.toString(), transport.body);
                } else {
                    String encoded = new JSONObject(transport.body).getString("data");
                    assertEquals(input.toString(), index == 1 || index == 2 ? aes.decode(encoded) : gzip.decode(encoded));
                }
                index++;
            }
        }
    }

    @Test
    public void trackingAcceptsPlainOkInBothEnvironmentsAndStillRejectsRealErrors() throws Exception {
        for (ApiEnvironment env : ApiEnvironment.values()) {
            for (ApiEndpoint endpoint : new ApiEndpoint[]{ApiEndpoint.EVENT_TRACKING, ApiEndpoint.AD_TRACKING}) {
                FakeTransport transport = new FakeTransport();
                ApiClient client = client(env, readyDevice("id"), transport);
                JSONArray events = new JSONArray().put(new JSONObject().put("event", "test-event"));
                for (String acknowledgement : new String[]{"ok", " \nok\r\n"}) {
                    transport.response = new HttpTransport.Response(200, acknowledgement);
                    assertEquals("ok", client.request(endpoint, events).get());
                }
                transport.response = new HttpTransport.Response(503, "ok");
                assertFailure(ApiException.Kind.HTTP, client.request(endpoint, events));
                transport.response = new HttpTransport.Response(200, "{\"code\":42,\"msg\":\"拒绝上报\"}");
                assertFailure(ApiException.Kind.BUSINESS, client.request(endpoint, events));
                transport.response = new HttpTransport.Response(200, "{\"status\":false,\"message\":\"拒绝上报\"}");
                assertFailure(ApiException.Kind.BUSINESS, client.request(endpoint, events));
                for (String invalid : new String[]{"failed", "", "{broken"}) {
                    transport.response = new HttpTransport.Response(200, invalid);
                    assertFailure(ApiException.Kind.PROTOCOL, client.request(endpoint, events));
                }
            }
        }
    }

    @Test
    public void plainOkCannotBeAcceptedAsConfigurationData() throws Exception {
        for (ApiEnvironment env : ApiEnvironment.values()) {
            FakeTransport transport = new FakeTransport();
            transport.response = new HttpTransport.Response(200, "ok");
            assertFailure(ApiException.Kind.PROTOCOL, client(env, readyDevice("id"), transport)
                    .request(ApiEndpoint.COMMON_CONFIG, new JSONObject()));
        }
    }

    @Test
    public void requestWaitsForOaidAndFailureUsesEmptyIdWithoutFallback() throws Exception {
        DeviceSession device = new DeviceSession("HONOR", "CLK-AN00");
        FakeTransport transport = new FakeTransport();
        JSONObject caller = new JSONObject().put("appId", 6007);
        CompletableFuture<Object> result = client(ApiEnvironment.TEST, device, transport)
                .request(ApiEndpoint.ADN_CONFIG, caller);
        assertFalse(result.isDone());
        assertEquals(0, transport.calls);
        caller.put("laterChange", "must not affect request");
        device.complete(OaidResult.failure("OAID unavailable"));
        result.get(1, TimeUnit.SECONDS);
        assertEquals("", transport.headers.get("device-id"));
        assertEquals(expectedAuth(""), transport.headers.get("authorization"));
        assertFalse(transport.url.contains("laterChange"));
        device.complete(OaidResult.fromIdentifier("late-oaid"));
        assertEquals("", device.deviceId().get());
    }

    @Test
    public void httpBusinessTransportAndDecodeFailuresStayDistinct() throws Exception {
        FakeTransport transport = new FakeTransport();
        ApiClient client = client(ApiEnvironment.PRODUCTION, readyDevice("id"), transport);
        transport.response = new HttpTransport.Response(503, "service unavailable");
        assertFailure(ApiException.Kind.HTTP, client.request(ApiEndpoint.COMMON_CONFIG, new JSONObject()));
        transport.response = new HttpTransport.Response(200, "{\"code\":42,\"msg\":\"业务失败\"}");
        assertFailure(ApiException.Kind.BUSINESS, client.request(ApiEndpoint.COMMON_CONFIG, new JSONObject()));
        transport.response = new HttpTransport.Response(200, "{\"code\":0,\"data\":\"bad cipher\"}");
        assertFailure(ApiException.Kind.PROTOCOL, client.request(ApiEndpoint.COMMON_CONFIG, new JSONObject()));
        transport.failure = new IOException("connection refused");
        assertFailure(ApiException.Kind.TRANSPORT, client.request(ApiEndpoint.COMMON_CONFIG, new JSONObject()));
    }

    @Test
    public void supportsStatusEnvelopesAndRawEncodedResponses() throws Exception {
        ApiResponseParser parser = new ApiResponseParser();
        assertEquals("yes", parser.unwrap("{\"status\":true,\"content\":\"yes\"}"));
        assertEquals("fallback", parser.unwrap("{\"status\":1,\"content\":null,\"data\":\"fallback\"}"));
        try {
            parser.unwrap("{\"status\":false,\"message\":\"拒绝\"}");
            fail("Business rejection must not be returned as successful data");
        } catch (ApiException error) {
            assertEquals(ApiException.Kind.BUSINESS, error.kind);
            assertEquals("拒绝", error.getMessage());
        }
        FakeTransport transport = new FakeTransport();
        transport.response = new HttpTransport.Response(200, aes.encode("{\"ok\":true}"));
        Object result = client(ApiEnvironment.PRODUCTION, readyDevice("id"), transport)
                .request(ApiEndpoint.COMMON_CONFIG, new JSONObject()).get();
        assertTrue(((JSONObject) result).getBoolean("ok"));
    }

    @Test
    public void rejectsUnknownEnvironmentAndMalformedCompression() throws Exception {
        try { ApiEnvironment.fromBuildValue("typo"); fail(); }
        catch (IllegalArgumentException expected) { /* Never silently select a backend. */ }
        try { gzip.decode("!!!!"); fail(); }
        catch (IOException expected) { /* Invalid custom alphabet. */ }
        try { gzip.decode("x"); fail(); }
        catch (IOException expected) { /* Invalid base64 group length. */ }
    }

    private ApiClient client(ApiEnvironment env, DeviceSession device, FakeTransport transport) {
        return new ApiClient(env, device,
                new RequestHeaders(6007, "1.00.07", ProtocolSecrets.authorizationSuffix(), device),
                transport, aes, gzip, Runnable::run);
    }

    private static DeviceSession readyDevice(String oaid) {
        DeviceSession device = new DeviceSession("HONOR", "CLK-AN00");
        device.complete(OaidResult.fromIdentifier(oaid));
        return device;
    }

    private static String expectedAuth(String deviceId) throws Exception {
        byte[] hash = MessageDigest.getInstance("MD5").digest(
                ("6007-" + ProtocolSecrets.authorizationSuffix() + deviceId).getBytes(StandardCharsets.UTF_8));
        StringBuilder hex = new StringBuilder();
        for (byte b : hash) hex.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        return hex.toString();
    }

    private static void assertFailure(ApiException.Kind kind, CompletableFuture<Object> result) throws Exception {
        try { result.get(); fail("Expected " + kind); }
        catch (ExecutionException error) {
            assertTrue(error.getCause() instanceof ApiException);
            assertEquals(kind, ((ApiException) error.getCause()).kind);
        }
    }

    private static final class FakeTransport implements HttpTransport {
        String method;
        String url;
        String body;
        Map<String, String> headers;
        int calls;
        IOException failure;
        Response response = new Response(200, "{\"code\":0,\"data\":{}}");

        @Override
        public Response execute(String method, String url, Map<String, String> headers, String body) throws IOException {
            calls++;
            this.method = method;
            this.url = url;
            this.headers = headers;
            this.body = body;
            if (failure != null) throw failure;
            return response;
        }
    }
}
