package gc.cp.jsj.ads.tabs;

import gc.cp.jsj.ads.config.RemoteAdConfig;
import gc.cp.jsj.ads.core.AdRequest;
import gc.cp.jsj.ads.tracking.AdTracker;
import gc.cp.jsj.ads.tracking.AdTrackingContext;
import java.util.concurrent.Executor;
import java.util.function.*;

/** One in-flight attempt across first home entry, Tab switches, cache waiting and exposure. */
public final class TabSwitchAdController implements AutoCloseable {
    public static final String SCENE = "tabSwitch";
    private static final long LOAD_TIMEOUT_MS = 30_000, SHOW_TIMEOUT_MS = 10_000;
    public interface Cancellation { void cancel(); }
    public interface Scheduler { Cancellation after(long millis, Runnable action); }
    private enum State { IDLE, LOADING, LOADED, READY, SHOW_REQUESTED, SHOWING }
    private final Supplier<RemoteAdConfig.Placement> placement;
    private final BooleanSupplier eligible;
    private final Function<RemoteAdConfig.Placement, AdRequest> factory;
    private final AdTracker tracker;
    private final Executor ui;
    private final Scheduler scheduler;
    private final Consumer<String> diagnostics, failure;
    private State state = State.IDLE;
    private boolean homeEntered, presentationAllowed, closed, rendering;
    private long generation;
    private AdRequest request;
    private AdTrackingContext tracking;
    private Cancellation timeout;

    public TabSwitchAdController(Supplier<RemoteAdConfig.Placement> placement, BooleanSupplier eligible,
            Function<RemoteAdConfig.Placement, AdRequest> factory, AdTracker tracker, Executor ui,
            Scheduler scheduler, Consumer<String> diagnostics, Consumer<String> failure, boolean restoredHomeEntry) {
        this.placement = placement; this.eligible = eligible; this.factory = factory; this.tracker = tracker;
        this.ui = ui; this.scheduler = scheduler; this.diagnostics = diagnostics; this.failure = failure;
        homeEntered = restoredHomeEntry;
    }

    /** Called once the home content/startup gate is ready, even if a splash is still covering it. */
    public void enterHome() {
        if (closed || homeEntered) return;
        homeEntered = true; trigger("home-entry");
    }
    public boolean hasEnteredHome() { return homeEntered; }
    public void tabChanged() { if (homeEntered) trigger("tab-switch"); }

    private void trigger(String reason) {
        if (closed) return;
        if (state != State.IDLE) { diagnostics.accept("skip-busy trigger=" + reason + " state=" + state); return; }
        var config = placement.get();
        if (!eligible.getAsBoolean() || config == null) {
            diagnostics.accept("skip-ineligible-or-unconfigured trigger=" + reason); return;
        }
        long round = ++generation;
        state = State.LOADING; rendering = false;
        tracking = tracker.newRequest(config.codeId, SCENE, false);
        diagnostics.accept("load trigger=" + reason + " type=" + config.type + " codeId=" + config.codeId);
        timeout = scheduler.after(LOAD_TIMEOUT_MS, () -> dispatch(round,
                () -> fail("加载/缓存", -10001, "30 秒内广告未就绪", rendering)));
        try {
            tracking.requested(); request = factory.apply(config);
            request.load(new AdRequest.Callback() {
                @Override public void loaded() { dispatch(round, () -> {
                    if (state != State.LOADING && state != State.LOADED) return;
                    var metadata = request.metadata(false); tracking.loaded(metadata.ecpm(), metadata.sdkName());
                    state = State.LOADED; diagnostics.accept("loaded");
                }); }
                @Override public void rendering() { dispatch(round, () -> rendering = true); }
                @Override public void ready() { dispatch(round, () -> {
                    if (state != State.LOADING && state != State.LOADED) return;
                    var metadata = request.metadata(false); tracking.loaded(metadata.ecpm(), metadata.sdkName());
                    cancelTimeout(); state = State.READY; diagnostics.accept("ready"); showIfAllowed();
                }); }
                @Override public void shown() { dispatch(round, () -> {
                    if (state != State.SHOW_REQUESTED) return;
                    var metadata = request.metadata(true); tracking.shown(metadata.ecpm(), metadata.sdkName());
                    cancelTimeout(); state = State.SHOWING; diagnostics.accept("shown");
                }); }
                @Override public void clicked() { dispatch(round, () -> {
                    if (state == State.SHOWING) tracking.clicked();
                }); }
                @Override public void closed() { dispatch(round, () -> { diagnostics.accept("closed"); settle(); }); }
                @Override public void note(String message) { dispatch(round, () -> diagnostics.accept(message)); }
                @Override public void fail(String stage, int code, String message) { dispatch(round,
                        () -> TabSwitchAdController.this.fail(stage, code, message,
                                rendering || state == State.SHOW_REQUESTED || state == State.SHOWING)); }
                @Override public void loadFailed(String stage, int code, String message) { dispatch(round,
                        () -> TabSwitchAdController.this.fail(stage, code, message, false)); }
            });
        } catch (RuntimeException | LinkageError error) { fail("请求", -10002, error.toString(), false); }
    }

    private void dispatch(long round, Runnable action) {
        ui.execute(() -> {
            if (closed || round != generation || state == State.IDLE) return;
            try { action.run(); }
            catch (RuntimeException | LinkageError error) {
                fail("回调", -10002, error.toString(), rendering || state == State.SHOW_REQUESTED || state == State.SHOWING);
            }
        });
    }
    public void setPresentationAllowed(boolean allowed) {
        presentationAllowed = allowed;
        if (!closed) showIfAllowed();
    }
    private void showIfAllowed() {
        if (state != State.READY || !presentationAllowed) return;
        if (!eligible.getAsBoolean()) { diagnostics.accept("discard-ineligible-before-show"); settle(); return; }
        state = State.SHOW_REQUESTED;
        long round = generation;
        timeout = scheduler.after(SHOW_TIMEOUT_MS, () -> dispatch(round,
                () -> fail("展示", -10003, "调用展示后 10 秒未收到曝光回调", true)));
        diagnostics.accept("show-requested");
        try { request.show(); }
        catch (RuntimeException | LinkageError error) { fail("展示", -10002, error.toString(), true); }
    }
    private void fail(String stage, int code, String message, boolean duringPresentation) {
        if (state == State.IDLE || closed) return;
        String reason = message == null ? "SDK 未提供具体原因" : message;
        if (duringPresentation && request != null) {
            try { tracking.source(request.metadata(state == State.SHOWING).sdkName()); }
            catch (RuntimeException | LinkageError ignored) { /* Metadata cannot prevent settling an error. */ }
        }
        tracking.failed(stage, code, reason, duringPresentation);
        String detail = "Tab广告" + stage + "失败；code=" + code + "；" + reason;
        diagnostics.accept(detail); settle(); failure.accept(detail);
    }
    /** Busy triggers are dropped, never queued for a surprise second presentation after close. */
    private void settle() {
        ++generation; cancelTimeout();
        var previous = request; request = null;
        if (tracking != null) { tracking.close(); tracking = null; }
        state = State.IDLE;
        if (previous != null) try { previous.close(); }
        catch (RuntimeException | LinkageError error) { diagnostics.accept("cleanup " + error); }
    }
    private void cancelTimeout() { if (timeout != null) { timeout.cancel(); timeout = null; } }
    public void cancel() { settle(); }
    @Override public void close() { if (closed) return; closed = true; settle(); }
}
