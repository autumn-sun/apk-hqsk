package gc.cp.jsj.tracking;

import android.os.Build;

import org.json.JSONException;
import org.json.JSONObject;

import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.device.DeviceSession;

/** Native equivalents of the reference's Quick App host metadata. */
public final class AndroidTrackingIdentity {
    private AndroidTrackingIdentity() {}

    public static JSONObject create(DeviceSession device) {
        try {
            String release = Build.VERSION.RELEASE;
            String systemVersion = "Android" + (release == null || release.isBlank() ? "" : " " + release.trim());
            return new JSONObject().put("brand", device.brand).put("model", device.model)
                    .put("originalBrand", device.brand).put("make", Build.MANUFACTURER)
                    .put("appVer", BuildConfig.VERSION_NAME).put("appId", BuildConfig.BUSINESS_APP_ID)
                    .put("packageName", "")
                    .put("versionCode", systemVersion)
                    .put("platform", "android").put("city", "");
        } catch (JSONException error) {
            throw new IllegalStateException("Cannot create tracking identity", error);
        }
    }
}
