package gc.cp.jsj.ads.core;

/** Real SDK status; the launch-screen timeout must never turn this into a false success. */
public record AdSdkState(Status status, int errorCode, String message) {
    public enum Status { NOT_STARTED, STARTING, READY, FAILED, DISABLED }

    public boolean ready() { return status == Status.READY; }
}
