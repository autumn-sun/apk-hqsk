package gc.cp.jsj.ads.demo.core;

import java.util.concurrent.Executor;
import gc.cp.jsj.ads.tracking.AdTrackingContext;

/** One manual attempt: wait for readiness, present once in foreground, and bound missing callbacks. */
public final class DemoAdSession implements AutoCloseable {
    public enum State { IDLE, LOADING, LOADED, READY, SHOW_REQUESTED, SHOWING, CLOSED, FAILED, DISPOSED }
    public interface Cancellation { void cancel(); }
    public interface Scheduler { Cancellation after(long delayMillis, Runnable action); }
    public interface Observer {
        void status(State state, String message);
        void failure(String stage, int code, String reason);
    }
    private final DemoAdRequest request;
    private final Executor ui;
    private final Scheduler scheduler;
    private final Observer observer;
    private final AdTrackingContext tracking;
    private State state = State.IDLE;
    private boolean foreground, released, presentationStarted;
    private Cancellation timeout;

    public DemoAdSession(DemoAdRequest request, Executor ui, Scheduler scheduler, Observer observer) {
        this(request, ui, scheduler, observer, AdTrackingContext.none());
    }
    public DemoAdSession(DemoAdRequest request, Executor ui, Scheduler scheduler, Observer observer,
                         AdTrackingContext tracking) {
        this.request = request; this.ui = ui; this.scheduler = scheduler; this.observer = observer;
        this.tracking = tracking;
    }
    public void start() {
        if (state != State.IDLE) return;
        update(State.LOADING, "开始加载广告");
        timeout = scheduler.after(30_000, () -> fail("加载/缓存/渲染", -10001, "等待 30 秒仍未就绪，SDK 未返回更多原因"));
        try {
            tracking.requested();
            request.load(new DemoAdRequest.Callback() {
                private void post(Runnable action) { ui.execute(() -> { if (active()) action.run(); }); }
                @Override public void loaded() { post(() -> {
                    var metadata = request.metadata(false);
                    tracking.loaded(metadata.ecpm(), metadata.sdkName());
                    if (state == State.LOADING) update(State.LOADED, "加载成功，等待缓存或渲染完成");
                }); }
                @Override public void rendering() { post(() -> presentationStarted = true); }
                @Override public void ready() { post(() -> {
                    if (state != State.LOADING && state != State.LOADED) return;
                    var metadata = request.metadata(false);
                    tracking.loaded(metadata.ecpm(), metadata.sdkName());
                    cancelTimeout(); update(State.READY, "广告就绪"); tryShow();
                }); }
                @Override public void shown() { post(() -> {
                    if (state != State.SHOW_REQUESTED) return;
                    var metadata = request.metadata(true);
                    tracking.shown(metadata.ecpm(), metadata.sdkName());
                    cancelTimeout(); update(State.SHOWING, "广告已展示");
                }); }
                @Override public void clicked() { post(() -> {
                    tracking.clicked(); observer.status(state, "广告点击回调");
                }); }
                @Override public void closed() { post(() -> {
                    tracking.close(); cancelTimeout(); update(State.CLOSED, "广告已关闭"); release();
                }); }
                @Override public void note(String message) { post(() -> observer.status(state, message)); }
                @Override public void fail(String stage, int code, String reason) { post(() -> DemoAdSession.this.fail(stage, code, reason)); }
                @Override public void loadFailed(String stage, int code, String reason) {
                    post(() -> DemoAdSession.this.fail(stage, code, reason, false));
                }
            });
        } catch (RuntimeException | LinkageError error) { fail("请求", -10002, error.toString()); }
    }
    private void tryShow() {
        if (!foreground || state != State.READY) return;
        presentationStarted = true;
        update(State.SHOW_REQUESTED, "开始展示，等待展示回调");
        timeout = scheduler.after(10_000, () -> fail("展示", -10003, "调用展示后 10 秒未收到展示回调，SDK 未返回更多原因"));
        try { request.show(); }
        catch (RuntimeException | LinkageError error) { fail("展示", -10002, error.toString()); }
    }
    public void resume() {
        foreground = true;
        if (active()) { try { request.resume(); } catch (RuntimeException | LinkageError e) { fail("恢复", -10002, e.toString()); } }
        tryShow();
    }
    public void pause() {
        foreground = false;
        if (active()) { try { request.pause(); } catch (RuntimeException | LinkageError e) { fail("暂停", -10002, e.toString()); } }
    }
    private boolean active() { return state != State.CLOSED && state != State.FAILED && state != State.DISPOSED; }
    private void fail(String stage, int code, String reason) {
        fail(stage, code, reason, presentationStarted);
    }
    private void fail(String stage, int code, String reason, boolean duringPresentation) {
        if (!active()) return;
        if (duringPresentation) tracking.source(request.metadata(state == State.SHOWING).sdkName());
        tracking.failed(stage, code, reason, duringPresentation);
        cancelTimeout(); state = State.FAILED; release();
        observer.failure(stage, code, reason == null || reason.isBlank() ? "SDK 未提供具体原因" : reason);
    }
    private void update(State value, String message) { state = value; observer.status(value, message); }
    private void cancelTimeout() { if (timeout != null) { timeout.cancel(); timeout = null; } }
    private void release() {
        if (released) return; released = true;
        try { request.close(); } catch (RuntimeException | LinkageError ignored) { /* Never retain a dead Activity after vendor cleanup fails. */ }
    }
    public State state() { return state; }
    @Override public void close() { tracking.close(); cancelTimeout(); if (state == State.DISPOSED) return; state = State.DISPOSED; release(); }
}
