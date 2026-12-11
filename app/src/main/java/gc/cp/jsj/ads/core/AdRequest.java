package gc.cp.jsj.ads.core;

/** One disposable SDK request; readiness and actual exposure are separate callbacks. */
public interface AdRequest extends AutoCloseable {
    interface Callback {
        void loaded();
        default void rendering() {}
        void ready();
        void shown();
        void clicked();
        void closed();
        void note(String message);
        void fail(String stage, int code, String reason);
        default void loadFailed(String stage, int code, String reason) { fail(stage, code, reason); }
    }
    void load(Callback callback);
    void show();
    default void resume() {}
    default void pause() {}
    default AdMetadata metadata(boolean showing) { return AdMetadata.EMPTY; }
    @Override void close();
}
