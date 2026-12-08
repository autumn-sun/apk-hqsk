package gc.cp.jsj.risk;

/** One immutable global snapshot. null passed means a decision has not been made yet. */
public final class RiskState {
    public enum Status { NOT_STARTED, CHECKING, PASSED, FAILED }
    public enum Reporting { NOT_STARTED, PENDING, SUCCEEDED, FAILED }

    public final long round;
    public final Status status;
    public final Boolean passed;
    public final RiskDecision decision;
    public final Reporting reporting;
    public final String reportingError;

    private RiskState(long round, Status status, RiskDecision decision, Reporting reporting, String error) {
        this.round = round;
        this.status = status;
        this.decision = decision;
        this.passed = decision == null ? null : decision.passed;
        this.reporting = reporting;
        this.reportingError = error;
    }

    public static RiskState initial() {
        return new RiskState(0, Status.NOT_STARTED, null, Reporting.NOT_STARTED, "");
    }

    public static RiskState checking(long round) {
        return new RiskState(round, Status.CHECKING, null, Reporting.NOT_STARTED, "");
    }

    public static RiskState completed(long round, RiskDecision result, Reporting reporting, String error) {
        return new RiskState(round, result.passed ? Status.PASSED : Status.FAILED, result, reporting, error);
    }
}
