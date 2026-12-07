package gc.cp.jsj.network;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.LinkedHashMap;
import java.util.Map;

import gc.cp.jsj.device.DeviceSession;

public final class RequestHeaders {
    private final int appId;
    private final String versionName;
    private final String authSuffix;
    private final DeviceSession device;

    public RequestHeaders(int appId, String versionName, String authSuffix, DeviceSession device) {
        this.appId = appId;
        this.versionName = versionName;
        this.authSuffix = authSuffix;
        this.device = device;
    }

    public Map<String, String> create(String deviceId) {
        String id = deviceId == null ? "" : deviceId;
        Map<String, String> headers = new LinkedHashMap<>();
        headers.put("Content-Type", "application/json");
        headers.put("device-id", id);
        headers.put("authorization", md5(appId + "-" + authSuffix + id));
        headers.put("appid", Integer.toString(appId));
        headers.put("appversion", versionName);
        headers.put("model", device.model);
        headers.put("brand", device.brand);
        return headers;
    }

    private static String md5(String text) {
        try {
            byte[] bytes = MessageDigest.getInstance("MD5").digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(32);
            for (byte value : bytes) {
                hex.append(Character.forDigit((value & 255) >>> 4, 16));
                hex.append(Character.forDigit(value & 15, 16));
            }
            return hex.toString();
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException("MD5 unavailable", error);
        }
    }
}
