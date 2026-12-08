package gc.cp.jsj.tracking;

import android.os.Build;
import org.json.JSONObject;
import org.junit.Test;

import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.device.DeviceSession;

import static org.junit.Assert.*;

public final class AndroidTrackingIdentityTest {
    @Test
    public void versionCodeIsSystemReleaseStringAndSourcePackageStartsUnknown() throws Exception {
        JSONObject identity = AndroidTrackingIdentity.create(new DeviceSession("HONOR", "test-phone"));
        assertTrue(identity.get("versionCode") instanceof String);
        assertEquals(Build.VERSION.RELEASE == null ? "" : Build.VERSION.RELEASE, identity.getString("versionCode"));
        assertEquals("", identity.getString("packageName"));
        assertEquals(BuildConfig.VERSION_NAME, identity.getString("appVer"));
    }
}
