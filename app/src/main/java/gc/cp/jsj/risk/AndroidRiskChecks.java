package gc.cp.jsj.risk;

import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.telephony.TelephonyManager;

/** Only SIM slot states and the fixed package candidates; no phone/storage/all-packages permission. */
public final class AndroidRiskChecks implements RiskEngine.DeviceChecks {
    private final Context context;

    public AndroidRiskChecks(Context context) { this.context = context.getApplicationContext(); }

    @Override
    @SuppressWarnings("deprecation")
    public SimObservation sim() {
        TelephonyManager phone = context.getSystemService(TelephonyManager.class);
        if (phone == null) return new SimObservation(SimObservation.Status.UNKNOWN, "无电话服务");
        int count = Build.VERSION.SDK_INT >= 30 ? phone.getActiveModemCount() : phone.getPhoneCount();
        return SimStateInspector.inspect(count, phone::getSimState);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean isPackageInstalled(String packageName) throws Exception {
        try {
            context.getPackageManager().getPackageInfo(packageName, 0);
            return true;
        } catch (PackageManager.NameNotFoundException absent) {
            return false;
        }
    }
}
