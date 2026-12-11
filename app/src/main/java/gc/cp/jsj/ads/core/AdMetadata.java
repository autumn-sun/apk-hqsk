package gc.cp.jsj.ads.core;

/** One SDK metadata snapshot keeps price and source tied to the same candidate or displayed ad. */
public record AdMetadata(String ecpm, String sdkName) {
    public static final AdMetadata EMPTY = new AdMetadata(null, null);
}
