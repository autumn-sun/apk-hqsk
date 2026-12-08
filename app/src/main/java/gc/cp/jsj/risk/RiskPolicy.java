package gc.cp.jsj.risk;

/** Business defaults are centralized so boundary decisions can be changed explicitly. */
public final class RiskPolicy {
    public final boolean blacklistFirst;
    public final boolean failOnUnknownSim;
    public final boolean failOnPackageQueryError;

    public RiskPolicy(boolean blacklistFirst, boolean failOnUnknownSim, boolean failOnPackageQueryError) {
        this.blacklistFirst = blacklistFirst;
        this.failOnUnknownSim = failOnUnknownSim;
        this.failOnPackageQueryError = failOnPackageQueryError;
    }

    public static RiskPolicy defaults() { return new RiskPolicy(true, true, true); }
}
