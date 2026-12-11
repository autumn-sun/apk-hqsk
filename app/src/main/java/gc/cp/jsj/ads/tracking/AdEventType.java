package gc.cp.jsj.ads.tracking;

/** Backend event numbers shared with quick-app-base. Closing an ad is not an error event. */
public final class AdEventType {
    public static final int REQUEST = 1, RESPONSE = 2, SHOW = 3, CLICK = 4, ERROR = 5;
    private AdEventType() {}
}
