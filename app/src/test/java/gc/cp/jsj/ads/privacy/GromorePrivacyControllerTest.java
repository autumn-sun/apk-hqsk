package gc.cp.jsj.ads.privacy;

import gc.cp.jsj.device.DeviceSession;
import gc.cp.jsj.oaid.OaidResult;
import org.junit.Test;
import static org.junit.Assert.*;

public final class GromorePrivacyControllerTest {
    @Test public void pendingOaidDoesNotBlockAndLaterResultIsAvailable() {
        DeviceSession device = new DeviceSession("HONOR", "test");
        var privacy = new GromorePrivacyController(device);
        assertEquals("", privacy.getDevOaid()); assertFalse(device.oaidResult().isDone());
        device.complete(OaidResult.fromIdentifier("test-oaid"));
        assertEquals("test-oaid", privacy.getDevOaid());
        assertTrue(privacy.getMediationPrivacyConfig().isCanUseOaid());
    }

    @Test public void oaidFailureDoesNotSubstituteAnotherIdentifier() {
        DeviceSession device = new DeviceSession("HONOR", "test");
        device.complete(OaidResult.failure("unavailable"));
        var privacy = new GromorePrivacyController(device);
        assertEquals("", privacy.getDevOaid()); assertEquals("", privacy.getDevImei());
        assertEquals("", privacy.getMacAddress()); assertEquals("", privacy.getAndroidId());
    }

    @Test public void existingPermissionScopeIsPreservedForAllAdapters() {
        var privacy = new GromorePrivacyController(new DeviceSession("HONOR", "test"));
        assertFalse(privacy.isCanUseLocation()); assertFalse(privacy.alist());
        assertFalse(privacy.isCanUsePhoneState()); assertFalse(privacy.isCanUseWifiState());
        assertFalse(privacy.isCanUseAndroidId()); assertFalse(privacy.isCanUseWriteExternal());
        assertFalse(privacy.isCanUsePermissionRecordAudio()); assertFalse(privacy.isCanUseMessage());
        assertTrue(privacy.getMediationPrivacyConfig().getCustomAppList().isEmpty());
        assertTrue(privacy.getMediationPrivacyConfig().getCustomDevImeis().isEmpty());
    }
}
