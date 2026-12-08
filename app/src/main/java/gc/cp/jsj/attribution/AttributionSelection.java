package gc.cp.jsj.attribution;

/** Frozen effective attribution for a single configuration response. */
public final class AttributionSelection {
    public enum Source { SERVER, LOCAL, NONE }

    public final String id;
    public final Source source;
    public final boolean cacheUpdated;
    public final String storageError;

    AttributionSelection(String id, Source source, boolean cacheUpdated, String storageError) {
        this.id = id;
        this.source = source;
        this.cacheUpdated = cacheUpdated;
        this.storageError = storageError;
    }

    public boolean fromLocal() { return source == Source.LOCAL; }
}
