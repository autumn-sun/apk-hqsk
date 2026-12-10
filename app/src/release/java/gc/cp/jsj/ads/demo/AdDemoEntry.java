package gc.cp.jsj.ads.demo;

import android.app.Activity;
import android.widget.FrameLayout;

/** Release deliberately has no demo UI, code IDs, Activity or risk bypass. */
public final class AdDemoEntry implements AutoCloseable {
    private AdDemoEntry() {}
    public static AdDemoEntry attach(Activity activity, FrameLayout root) { return new AdDemoEntry(); }
    public void setHomeVisible(boolean visible) {}
    public void applyInsets(int left, int top, int right, int bottom) {}
    @Override public void close() {}
}
