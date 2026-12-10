package gc.cp.jsj.ads.core;

/** Vendor boundary. Starting the SDK does not depend on the current risk decision. */
public interface AdSdkClient {
    interface Callback {
        void success();
        void fail(int code, String message);
    }

    void start(Callback callback);
}
