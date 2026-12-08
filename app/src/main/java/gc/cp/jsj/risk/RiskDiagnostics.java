package gc.cp.jsj.risk;

import org.json.JSONObject;
import gc.cp.jsj.attribution.AttributionSelection;

public interface RiskDiagnostics {
    RiskDiagnostics NONE = new RiskDiagnostics() {};

    default void onTrackingInitialized(long round, JSONObject base) {}
    default void onAttributionResolved(long round, AttributionSelection selection) {}
    default void onState(RiskState state) {}
}
