package gc.cp.jsj.oaid;

import org.junit.Test;

import java.io.IOException;

import static org.junit.Assert.*;

public final class OaidResultTest {
    @Test
    public void validOaidKeepsOriginalValue() {
        String value = "a9d53127-9e21-4bf6-a7ca-2ea90a12c605";
        OaidResult result = OaidResult.fromIdentifier(value);
        assertTrue(result.successful);
        assertEquals(value, result.detail);
    }

    @Test
    public void unavailableIdentifiersNeverReportSuccess() {
        for (String value : new String[]{null, "", "  ", "00000000-0000-0000-0000-000000000000", "0000000000000000"}) {
            assertFalse("Must reject unavailable OAID: " + value,
                    OaidResult.fromIdentifier(value).successful);
        }
    }

    @Test
    public void wrappedSdkErrorRetainsUnderlyingCause() {
        OaidResult result = OaidResult.fromError(new RuntimeException(
                "SDK failed", new IOException("service connection refused")));
        assertFalse(result.successful);
        assertTrue(result.detail.contains("SDK failed"));
        assertTrue(result.detail.contains("IOException: service connection refused"));
    }

    @Test
    public void trackingRestrictionHasReadableReason() {
        OaidResult result = OaidResult.fromError(
                new IllegalStateException("User has disabled advertising identifier"));
        assertFalse(result.successful);
        assertTrue(result.detail.contains("系统已限制广告跟踪"));
        assertTrue(result.detail.contains("User has disabled advertising identifier"));
    }

    @Test
    public void missingSdkErrorStillHasReason() {
        OaidResult result = OaidResult.fromError(null);
        assertFalse(result.successful);
        assertFalse(result.detail.isEmpty());
    }
}
