package gc.cp.jsj.startup;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import java.util.ArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.*;
import org.robolectric.util.ReflectionHelpers;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = android.app.Application.class)
@LooperMode(LooperMode.Mode.PAUSED)
public final class LaunchFirstFrameTest {
    @Test public void hardwarePathWaitsForFrameCommitAndInvokesOnlyTheLatestPendingEntry() {
        try (var activity = Robolectric.buildActivity(Activity.class).setup()) {
            View root = new View(activity.get()) { @Override public boolean isHardwareAccelerated() { return true; } };
            activity.get().setContentView(root); ArrayList<String> events = new ArrayList<>(); AtomicInteger calls = new AtomicInteger();
            try (var frame = new LaunchFirstFrame(root, new Handler(Looper.getMainLooper()), events::add)) {
                frame.afterFrame(() -> calls.addAndGet(100)); frame.afterFrame(calls::incrementAndGet);
                root.getViewTreeObserver().dispatchOnPreDraw(); root.getViewTreeObserver().dispatchOnDraw();
                shadowOf(Looper.getMainLooper()).idle(); assertEquals(0, calls.get());
                ArrayList<Runnable> callbacks = ReflectionHelpers.callInstanceMethod(root.getViewTreeObserver(), "captureFrameCommitCallbacks");
                assertNotNull(callbacks); for (Runnable callback : callbacks) callback.run();
                shadowOf(Looper.getMainLooper()).idle(); assertEquals(1, calls.get());
                assertTrue(events.contains("launch.first.frame.committed"));
                frame.afterFrame(calls::incrementAndGet); assertEquals(2, calls.get());
            }
        }
    }
    @Test @Config(sdk = 28) public void softwareAndLegacyPathPostsWorkAfterTheDrawCallback() {
        try (var activity = Robolectric.buildActivity(Activity.class).setup()) {
            View root = new View(activity.get()); activity.get().setContentView(root); AtomicInteger calls = new AtomicInteger();
            try (var frame = new LaunchFirstFrame(root, new Handler(Looper.getMainLooper()), ignored -> {})) {
                frame.afterFrame(calls::incrementAndGet);
                root.getViewTreeObserver().dispatchOnPreDraw(); root.getViewTreeObserver().dispatchOnDraw();
                assertEquals(0, calls.get()); shadowOf(Looper.getMainLooper()).idle(); assertEquals(1, calls.get());
                root.getViewTreeObserver().dispatchOnDraw(); shadowOf(Looper.getMainLooper()).idle(); assertEquals(1, calls.get());
            }
        }
    }
    @Test public void closingAfterDrawCancelsQueuedWork() {
        try (var activity = Robolectric.buildActivity(Activity.class).setup()) {
            View root = new View(activity.get()); activity.get().setContentView(root); AtomicInteger calls = new AtomicInteger();
            var frame = new LaunchFirstFrame(root, new Handler(Looper.getMainLooper()), ignored -> {});
            frame.afterFrame(calls::incrementAndGet); root.getViewTreeObserver().dispatchOnPreDraw(); root.getViewTreeObserver().dispatchOnDraw(); frame.close();
            shadowOf(Looper.getMainLooper()).idle(); assertEquals(0, calls.get());
        }
    }
}
