package gc.cp.jsj.ads.config;

/** Process-local snapshot, replaced for each successful configuration response. */
public final class AdConfigStore {
    private volatile RemoteAdConfig current = RemoteAdConfig.EMPTY;
    public RemoteAdConfig current() { return current; }
    public void update(Object response) { current = RemoteAdConfig.fromResponse(response); }
    public void clear() { current = RemoteAdConfig.EMPTY; }
}
