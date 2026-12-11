package gc.cp.jsj.ads.demo.core;

/** A single, disposable vendor request. Callbacks can arrive on any thread. */
public interface DemoAdRequest extends AutoCloseable {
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
    default String price(boolean showing) { return null; }
    @Override void close();
}
