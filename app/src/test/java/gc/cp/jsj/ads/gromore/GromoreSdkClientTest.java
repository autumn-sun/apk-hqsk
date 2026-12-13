package gc.cp.jsj.ads.gromore;

import android.app.Application;
import android.content.Context;
import com.bytedance.sdk.openadsdk.TTAdConfig;
import com.bytedance.sdk.openadsdk.TTAdSdk;
import gc.cp.jsj.ads.core.AdSdkClient;
import gc.cp.jsj.device.DeviceSession;
import org.junit.*;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.*;
import static org.junit.Assert.*;

/** Uses the real 7.9.2.3 config API, replacing only the vendor's network/native entry points. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class, manifest = Config.NONE,
        instrumentedPackages = "com.bytedance.sdk.openadsdk",
        shadows = GromoreSdkClientTest.SdkShadow.class)
public final class GromoreSdkClientTest {
    @Implements(TTAdSdk.class)
    public static class SdkShadow {
        static TTAdConfig config;
        static TTAdSdk.Callback callback;
        static boolean initResult, ready;
        @Implementation protected static void __staticInitializer__() {}
        @Implementation protected static boolean init(Context context, TTAdConfig value) {
            config = value; return initResult;
        }
        @Implementation protected static void start(TTAdSdk.Callback value) { callback = value; }
        @Implementation protected static boolean isSdkReady() { return ready; }
    }
    private final DeviceSession device = new DeviceSession("HONOR", "test");
    private int successes, errorCode;
    private String error;
    private final AdSdkClient.Callback result = new AdSdkClient.Callback() {
        @Override public void success() { successes++; }
        @Override public void fail(int code, String message) { errorCode = code; error = message; }
    };
    @Before public void reset() {
        SdkShadow.config = null; SdkShadow.callback = null;
        SdkShadow.initResult = true; SdkShadow.ready = false;
    }
    private void start() { new GromoreSdkClient(RuntimeEnvironment.getApplication(), device).start(result); }

    @Test public void configuresMediationWithCorrectIdentityAndStartsWhileOaidIsStillPending() {
        start();
        assertNotNull(SdkShadow.callback); assertFalse(device.oaidResult().isDone());
        assertEquals("5944950", SdkShadow.config.getAppId());
        assertTrue(SdkShadow.config.isUseMediation()); assertFalse(SdkShadow.config.isSupportMultiProcess());
        assertTrue(SdkShadow.config.isAllowShowNotify());
        assertNotNull(SdkShadow.config.getMediationConfig());
        assertEquals(gc.cp.jsj.BuildConfig.DEBUG && gc.cp.jsj.BuildConfig.GROMORE_PREVIEW_ENABLED,
                SdkShadow.config.getMediationConfig().isOpenAdnTest());
        assertEquals("", SdkShadow.config.getCustomController().getDevOaid());
        // Verify the installed controller supplies the String consumed by both matched adapters
        // before SDK start; a Boolean false would leave Baidu's listener enabled.
        assertEquals("0", SdkShadow.config.getCustomController().userPrivacyConfig().get("installUninstallListen"));
        assertFalse(SdkShadow.config.getCustomController().alist());
        assertEquals(0, successes); assertNull(error);
    }
    @Test public void onlyActualReadySuccessReleasesStartup() {
        start(); SdkShadow.ready = true; SdkShadow.callback.success();
        assertEquals(1, successes); assertNull(error);
    }
    @Test public void contradictorySuccessIsReportedAsFailure() {
        start(); SdkShadow.callback.success();
        assertEquals(0, successes); assertEquals(-3, errorCode); assertTrue(error.contains("isSdkReady=false"));
    }
    @Test public void failedInitDoesNotCallStart() {
        SdkShadow.initResult = false; start();
        assertNull(SdkShadow.callback); assertEquals(-2, errorCode); assertEquals(0, successes);
    }
    @Test public void vendorFailureCodeAndMessageArePreserved() {
        start(); SdkShadow.callback.fail(1234, "vendor error");
        assertEquals(1234, errorCode); assertEquals("vendor error", error); assertEquals(0, successes);
    }
}
