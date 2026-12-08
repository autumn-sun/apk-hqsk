package gc.cp.jsj.risk;

public final class SimObservation {
    public enum Status { PRESENT, ABSENT, UNKNOWN }

    public final Status status;
    public final String detail;

    public SimObservation(Status status, String detail) {
        this.status = status;
        this.detail = detail;
    }
}
