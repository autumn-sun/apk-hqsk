package gc.cp.jsj.risk;

/** Terminal business decision; reporting success is tracked separately. */
public final class RiskDecision {
    public final boolean passed;
    public final String code;
    public final String reason;
    public final String matchedPackage;
    public final String attributionId;
    public final boolean usedLocalAttribution;

    private RiskDecision(boolean passed, String code, String reason, String matchedPackage) {
        this(passed, code, reason, matchedPackage, "", false);
    }

    private RiskDecision(boolean passed, String code, String reason, String matchedPackage,
                         String attributionId, boolean usedLocalAttribution) {
        this.passed = passed;
        this.code = code;
        this.reason = reason;
        this.matchedPackage = matchedPackage;
        this.attributionId = attributionId;
        this.usedLocalAttribution = usedLocalAttribution;
    }

    public static RiskDecision pass(String code, String reason) {
        return new RiskDecision(true, code, reason, "");
    }

    public static RiskDecision fail(String code, String reason) {
        return new RiskDecision(false, code, reason, "");
    }

    public static RiskDecision packageFailure(String packageName, String reason) {
        return new RiskDecision(false, "RISK_PACKAGE_INSTALLED", reason, packageName);
    }

    public RiskDecision withAttribution(String id, boolean fromLocal) {
        String message = passed && fromLocal ? reason + "；本次使用本地 attributionId=" + id : reason;
        return new RiskDecision(passed, code, message, matchedPackage, id, fromLocal);
    }
}
