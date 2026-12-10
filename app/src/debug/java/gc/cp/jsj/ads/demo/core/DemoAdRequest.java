package gc.cp.jsj.ads.demo.core;

/** A single, disposable vendor request. Callbacks can arrive on any thread. */
public interface DemoAdRequest extends AutoCloseable {
    interface Callback {
        void loaded();
        void ready();
        void shown();
        void clicked();
        void closed();
        void note(String message);
        void fail(String stage, int code, String reason);
    }
    void load(Callback callback);
    void show();
    default void resume() {}
    default void pause() {}
    @Override void close();
}
