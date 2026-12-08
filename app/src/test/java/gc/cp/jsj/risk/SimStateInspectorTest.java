package gc.cp.jsj.risk;

import android.telephony.TelephonyManager;
import org.junit.Test;
import static org.junit.Assert.*;

public final class SimStateInspectorTest {
    @Test
    public void secondSlotCardAndLockedCardsCountAsPresent() {
        for (int state : new int[]{TelephonyManager.SIM_STATE_READY, TelephonyManager.SIM_STATE_PIN_REQUIRED,
                TelephonyManager.SIM_STATE_PUK_REQUIRED, TelephonyManager.SIM_STATE_NETWORK_LOCKED}) {
            assertEquals(SimObservation.Status.PRESENT, SimStateInspector.inspect(2,
                    slot -> slot == 0 ? TelephonyManager.SIM_STATE_ABSENT : state).status);
        }
    }

    @Test
    public void onlyAllExplicitAbsentMeansNoCard() {
        assertEquals(SimObservation.Status.ABSENT, SimStateInspector.inspect(2,
                slot -> TelephonyManager.SIM_STATE_ABSENT).status);
        for (int state : new int[]{TelephonyManager.SIM_STATE_UNKNOWN, TelephonyManager.SIM_STATE_NOT_READY}) {
            assertEquals(SimObservation.Status.UNKNOWN, SimStateInspector.inspect(2,
                    slot -> slot == 0 ? TelephonyManager.SIM_STATE_ABSENT : state).status);
        }
        assertEquals(SimObservation.Status.UNKNOWN, SimStateInspector.inspect(0, slot -> 0).status);
    }

    @Test
    public void failedSlotDoesNotHideAWorkingSecondSlot() {
        assertEquals(SimObservation.Status.PRESENT, SimStateInspector.inspect(2, slot -> {
            if (slot == 0) throw new SecurityException("unavailable slot");
            return TelephonyManager.SIM_STATE_READY;
        }).status);
        assertEquals(SimObservation.Status.UNKNOWN, SimStateInspector.inspect(2, slot -> {
            if (slot == 0) throw new SecurityException("unavailable slot");
            return TelephonyManager.SIM_STATE_ABSENT;
        }).status);
    }
}
