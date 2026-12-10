package gc.cp.jsj.ads.privacy;

import com.bytedance.sdk.openadsdk.TTCustomController;
import com.bytedance.sdk.openadsdk.mediation.init.IMediationPrivacyConfig;
import com.bytedance.sdk.openadsdk.mediation.init.MediationPrivacyConfig;
import gc.cp.jsj.device.DeviceSession;
import java.util.Collections;
import java.util.List;

/** Keeps the existing permission scope; a pending app OAID lookup never blocks SDK startup. */
public final class GromorePrivacyController extends TTCustomController {
    private final DeviceSession device;
    private final MediationPrivacyConfig mediation = new MediationPrivacyConfig() {
        @Override public List<String> getCustomAppList() { return Collections.emptyList(); }
        @Override public List<String> getCustomDevImeis() { return Collections.emptyList(); }
        @Override public boolean isCanUseOaid() { return true; }
    };

    public GromorePrivacyController(DeviceSession device) { this.device = device; }

    @Override public boolean isCanUseLocation() { return false; }
    @Override public boolean alist() { return false; }
    @Override public boolean isCanUsePhoneState() { return false; }
    @Override public boolean isCanUseWifiState() { return false; }
    @Override public boolean isCanUseWriteExternal() { return false; }
    @Override public boolean isCanUseAndroidId() { return false; }
    @Override public boolean isCanUsePermissionRecordAudio() { return false; }
    @Override public boolean isCanUseMessage() { return false; }
    @Override public String getDevImei() { return ""; }
    @Override public String getMacAddress() { return ""; }
    @Override public String getAndroidId() { return ""; }
    @Override public String getDevOaid() { return device.deviceId().getNow(""); }
    @Override public IMediationPrivacyConfig getMediationPrivacyConfig() { return mediation; }
}
