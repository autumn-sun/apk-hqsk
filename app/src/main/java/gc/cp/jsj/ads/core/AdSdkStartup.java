package gc.cp.jsj.ads.core;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Process-scoped SDK startup, shared by activities and repeated Scheme entries. */
public final class AdSdkStartup {
    private final AdSdkClient client;
    private final Consumer<AdSdkState> diagnostics;
    private final CompletableFuture<AdSdkState> result = new CompletableFuture<>();
    private volatile AdSdkState state = new AdSdkState(AdSdkState.Status.NOT_STARTED, 0, "");

    public AdSdkStartup(AdSdkClient client, Consumer<AdSdkState> diagnostics) {
        this(client, diagnostics, true);
    }

    public AdSdkStartup(AdSdkClient client, Consumer<AdSdkState> diagnostics, boolean enabled) {
        this.client = client; this.diagnostics = diagnostics;
        if (!enabled) {
            state = new AdSdkState(AdSdkState.Status.DISABLED, 0, "GroMore AppId is empty");
            result.complete(state);
            diagnostics.accept(state);
        }
    }

    /** Invoke on the main thread after the existing consent/channel entry gate. */
    public synchronized CompletableFuture<AdSdkState> start() {
        if (state.status() != AdSdkState.Status.NOT_STARTED) return result.thenApply(value -> value);
        state = new AdSdkState(AdSdkState.Status.STARTING, 0, "");
        diagnostics.accept(state);
        try {
            client.start(new AdSdkClient.Callback() {
                @Override public void success() { finish(new AdSdkState(AdSdkState.Status.READY, 0, "")); }
                @Override public void fail(int code, String message) {
                    finish(new AdSdkState(AdSdkState.Status.FAILED, code, message == null ? "" : message));
                }
            });
        } catch (RuntimeException | LinkageError error) {
            finish(new AdSdkState(AdSdkState.Status.FAILED, -1, error.toString()));
        }
        return result.thenApply(value -> value);
    }

    private synchronized void finish(AdSdkState value) {
        if (state.status() != AdSdkState.Status.STARTING) return;
        state = value; diagnostics.accept(value); result.complete(value);
    }

    public AdSdkState state() { return state; }
    public boolean isReady() { return state.ready(); }

    /** Observe before invoking the potentially blocking main-thread API; this never starts the SDK. */
    public CompletableFuture<AdSdkState> completion() { return result.thenApply(value -> value); }

}
