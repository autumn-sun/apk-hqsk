package gc.cp.jsj.support;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.URI;
import java.net.URLDecoder;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executor;

import gc.cp.jsj.api.AggApi;
import gc.cp.jsj.api.EventTrackingApi;
import gc.cp.jsj.attribution.AttributionRepository;
import gc.cp.jsj.config.ApiEnvironment;
import gc.cp.jsj.crypto.AesCodec;
import gc.cp.jsj.crypto.GzipCustomCodec;
import gc.cp.jsj.crypto.ProtocolSecrets;
import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.network.ApiClient;
import gc.cp.jsj.network.HttpTransport;
import gc.cp.jsj.network.RequestHeaders;
import gc.cp.jsj.oaid.OaidResult;
import gc.cp.jsj.startup.StartupConfigLoader;
import gc.cp.jsj.tracking.EventTracker;

/** In-memory server only. These tests never connect to the real test or production hosts. */
public final class TrackingFixture {
    public final DeviceSession device = new DeviceSession("HONOR", "test-phone");
    public final List<JSONObject> configRequests = new ArrayList<>();
    public final List<JSONArray> events = new ArrayList<>();
    public final List<String> trackingUrls = new ArrayList<>();
    public final List<String> trace = new ArrayList<>();
    public final Map<String, JSONObject> configByChannel = new HashMap<>();
    public final StartupConfigLoader loader;
    public final EventTracker tracker;
    public final MemoryAttributionStore attributionStore = new MemoryAttributionStore();
    public final AttributionRepository attribution = new AttributionRepository(attributionStore);
    public Object defaultConfig = new JSONObject().put("attributionId", "server-id").put("ip", 1);
    public boolean failConfig;
    public boolean failEvents;
    public String eventAcknowledgement;

    public TrackingFixture() throws Exception { this(Runnable::run); }

    public TrackingFixture(Executor network) throws Exception {
        HttpTransport transport = (method, url, headers, body) -> {
            try {
                Object payload;
                if (url.startsWith(ApiEnvironment.TEST.aggHost)) {
                    trace.add("config");
                    JSONObject params = new JSONObject();
                    String query = new URI(url).getRawQuery();
                    for (String pair : query.split("&")) {
                        String[] parts = pair.split("=", 2);
                        params.put(URLDecoder.decode(parts[0], "UTF-8"),
                                URLDecoder.decode(parts.length == 1 ? "" : parts[1], "UTF-8"));
                    }
                    configRequests.add(params);
                    if (failConfig) throw new IOException("synthetic config failure");
                    payload = configByChannel.getOrDefault(params.optString("channel", ""),
                            defaultConfig instanceof JSONObject ? (JSONObject) defaultConfig : null);
                    if (payload == null) payload = defaultConfig;
                } else {
                    trace.add("event");
                    trackingUrls.add(url);
                    events.add(new JSONArray(body));
                    if (failEvents) throw new IOException("synthetic reporting failure");
                    if (eventAcknowledgement != null) return new HttpTransport.Response(200, eventAcknowledgement);
                    payload = new JSONObject().put("accepted", true);
                }
                return new HttpTransport.Response(200, new JSONObject().put("code", 0).put("data", payload).toString());
            } catch (IOException error) { throw error; }
            catch (Exception error) { throw new IOException(error); }
        };
        ApiClient client = new ApiClient(ApiEnvironment.TEST, device,
                new RequestHeaders(6007, "1.00.07", ProtocolSecrets.authorizationSuffix(), device), transport,
                new AesCodec(ProtocolSecrets.aesKey()), new GzipCustomCodec(ProtocolSecrets.alphabet()), network);
        loader = new StartupConfigLoader(device, new AggApi(client), 6007);
        JSONObject identity = new JSONObject().put("appId", 6007).put("brand", "honor")
                .put("originalBrand", "honor").put("model", "test-phone").put("appVer", "1.00.07")
                .put("packageName", "").put("platform", "android").put("versionCode", "Android 15");
        tracker = new EventTracker(device, new EventTrackingApi(client), identity);
    }

    public void ready() { device.complete(OaidResult.fromIdentifier("real-test-oaid")); }
}
