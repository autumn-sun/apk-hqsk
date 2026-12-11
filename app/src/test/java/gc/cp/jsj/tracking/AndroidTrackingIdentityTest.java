package gc.cp.jsj.tracking;

import android.os.Build;
import org.json.JSONObject;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.util.ReflectionHelpers;

import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.device.DeviceSession;

import static org.junit.Assert.*;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
public final class AndroidTrackingIdentityTest {
    @Test
    public void versionCodeIsSystemReleaseStringAndSourcePackageStartsUnknown() throws Exception {
        ReflectionHelpers.setStaticField(Build.VERSION.class, "RELEASE", "14");
        JSONObject identity = AndroidTrackingIdentity.create(new DeviceSession("HONOR", "test-phone"));
        assertTrue(identity.get("versionCode") instanceof String);
        assertEquals("Android 14", identity.getString("versionCode"));
        assertEquals("", identity.getString("packageName"));
        assertEquals(BuildConfig.VERSION_NAME, identity.getString("appVer"));
    }
}
