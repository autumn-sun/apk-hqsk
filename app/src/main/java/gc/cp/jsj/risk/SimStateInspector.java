package gc.cp.jsj.risk;

import android.telephony.TelephonyManager;

import java.util.function.IntUnaryOperator;

/** Multi-slot aggregation: a present card wins; unknown slots never become a no-card result. */
public final class SimStateInspector {
    private SimStateInspector() {}

    public static SimObservation inspect(int count, IntUnaryOperator readState) {
        if (count <= 0) return new SimObservation(SimObservation.Status.UNKNOWN, "没有可查询的逻辑卡槽");
        StringBuilder detail = new StringBuilder();
        boolean unknown = false;
        for (int slot = 0; slot < count; slot++) {
            try {
                int state = readState.applyAsInt(slot);
                detail.append("slot").append(slot).append('=').append(state).append(';');
                switch (state) {
                    case TelephonyManager.SIM_STATE_ABSENT: break;
                    case TelephonyManager.SIM_STATE_READY:
                    case TelephonyManager.SIM_STATE_PIN_REQUIRED:
                    case TelephonyManager.SIM_STATE_PUK_REQUIRED:
                    case TelephonyManager.SIM_STATE_NETWORK_LOCKED:
                    case TelephonyManager.SIM_STATE_PERM_DISABLED:
                    case TelephonyManager.SIM_STATE_CARD_IO_ERROR:
                    case TelephonyManager.SIM_STATE_CARD_RESTRICTED:
                        return new SimObservation(SimObservation.Status.PRESENT, detail.toString());
                    default: unknown = true;
                }
            } catch (RuntimeException error) {
                unknown = true;
                detail.append("slot").append(slot).append(':').append(RiskEngine.describe(error)).append(';');
            }
        }
        return new SimObservation(unknown ? SimObservation.Status.UNKNOWN : SimObservation.Status.ABSENT,
                detail.toString());
    }
}
