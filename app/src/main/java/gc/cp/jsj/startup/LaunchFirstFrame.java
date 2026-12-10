package gc.cp.jsj.startup;

import android.os.Build;
import android.os.Handler;
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.function.Consumer;

/** Submit the lightweight launch frame before invoking any synchronous SDK startup work. */
public final class LaunchFirstFrame implements AutoCloseable {
    private final View root;
    private final Handler main;
    private final Consumer<String> diagnostics;
    private final ViewTreeObserver.OnPreDrawListener beforeDraw = this::beforeDraw;
    private final ViewTreeObserver.OnDrawListener draw = this::draw;
    private final Runnable committed = this::mainPostFinish;
    private final Runnable finish = this::finish;
    private final Runnable removeDraw = this::removeDraw;
    private final ViewTreeObserver observer;
    private Runnable pending;
    private boolean hardwareCommit, drawn, ready, closed;

    public LaunchFirstFrame(View root, Handler main, Consumer<String> diagnostics) {
        this.root = root; this.main = main; this.diagnostics = diagnostics;
        observer = root.getViewTreeObserver(); observer.addOnPreDrawListener(beforeDraw); observer.addOnDrawListener(draw);
    }
    /** New links before the first frame replace the pending entry; its parameters are read on dispatch. */
    public void afterFrame(Runnable action) {
        if (closed) return;
        if (ready) action.run(); else pending = action;
    }
    public void cancelPending() { pending = null; }
    private boolean beforeDraw() {
        if (observer.isAlive()) observer.removeOnPreDrawListener(beforeDraw);
        root.getViewTreeObserver().removeOnPreDrawListener(beforeDraw);
        if (!closed && Build.VERSION.SDK_INT >= 29 && root.isHardwareAccelerated()) {
            hardwareCommit = true; root.getViewTreeObserver().registerFrameCommitCallback(committed);
        }
        return true;
    }
    private void draw() {
        if (closed || drawn) return;
        drawn = true; diagnostics.accept("launch.first.draw"); main.post(removeDraw);
        // Software rendering and Android 9 have no hardware frame-commit callback.
        if (!hardwareCommit) main.post(finish);
    }
    private void mainPostFinish() { main.post(finish); }
    private void removeDraw() {
        if (observer.isAlive()) observer.removeOnDrawListener(draw);
        ViewTreeObserver current = root.getViewTreeObserver();
        if (current != observer && current.isAlive()) current.removeOnDrawListener(draw);
    }
    private void finish() {
        if (closed || ready) return;
        ready = true; diagnostics.accept(hardwareCommit ? "launch.first.frame.committed" : "launch.first.draw.dispatched");
        Runnable action = pending; pending = null; if (action != null) action.run();
    }
    @Override public void close() {
        closed = true; pending = null; main.removeCallbacks(finish); main.removeCallbacks(removeDraw); removeDraw();
        if (observer.isAlive()) observer.removeOnPreDrawListener(beforeDraw);
        ViewTreeObserver current = root.getViewTreeObserver();
        if (current.isAlive()) {
            current.removeOnPreDrawListener(beforeDraw);
            if (Build.VERSION.SDK_INT >= 29) current.unregisterFrameCommitCallback(committed);
        }
    }
}
