package gc.cp.jsj.risk;

import org.json.JSONObject;

import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.attribution.AttributionSelection;

/** Debug diagnostics only; selected by AppServices, never used in Release. */
public final class LogcatRiskDiagnostics implements RiskDiagnostics {
    @Override
    public void onAttributionResolved(long round, AttributionSelection selection) {
        String message = "round=" + round + " source=" + selection.source + " attributionId=" + selection.id
                + " cacheUpdated=" + selection.cacheUpdated + " storageError=" + selection.storageError;
        if (selection.storageError.isEmpty()) AppLog.d(AppLog.Category.ATTRIBUTION, "attribution.resolve", message);
        else AppLog.w(AppLog.Category.ATTRIBUTION, "attribution.resolve", message);
    }

    @Override
    public void onTrackingInitialized(long round, JSONObject base) {
        AppLog.d(AppLog.Category.TRACKER_INIT, "tracker.init", "round=" + round + " params=" + base);
    }

    @Override
    public void onState(RiskState state) {
        RiskDecision decision = state.decision;
        AppLog.d(AppLog.Category.RISK, "risk.state", "round=" + state.round + " status=" + state.status + " passed=" + state.passed
                + (decision == null ? "" : " code=" + decision.code + " reason=" + decision.reason
                + " matchedPackage=" + decision.matchedPackage)
                + (decision == null ? "" : " attributionId=" + decision.attributionId
                + " usedLocalAttribution=" + decision.usedLocalAttribution)
                + " reporting=" + state.reporting + " reportingError=" + state.reportingError
                + " thread=" + Thread.currentThread().getName());
    }

}
