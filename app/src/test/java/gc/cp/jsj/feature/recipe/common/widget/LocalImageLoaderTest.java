package gc.cp.jsj.feature.recipe.common.widget;

import android.app.Application;
import android.graphics.Bitmap;
import android.graphics.drawable.BitmapDrawable;
import android.os.Looper;
import android.widget.ImageView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.*;
import org.robolectric.annotation.Config;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class LocalImageLoaderTest {
    private static final class Queue extends AbstractExecutorService {
        final java.util.Queue<Runnable> pending = new ArrayDeque<>();
        boolean stopped;
        @Override public void execute(Runnable task) { pending.add(task); }
        void drain() { while (!pending.isEmpty()) pending.remove().run(); shadowOf(Looper.getMainLooper()).idle(); }
        @Override public void shutdown() { stopped = true; }
        @Override public List<Runnable> shutdownNow() { stopped = true; List<Runnable> tasks = new ArrayList<>(pending); pending.clear(); return tasks; }
        @Override public boolean isShutdown() { return stopped; }
        @Override public boolean isTerminated() { return stopped; }
        @Override public boolean awaitTermination(long timeout, TimeUnit unit) { return stopped; }
    }
    @Test public void concurrentBindsDecodeOnceAndAlreadyBoundViewsDoNotRequeue() {
        var app = RuntimeEnvironment.getApplication(); Queue queue = new Queue(); AtomicInteger decodes = new AtomicInteger();
        Bitmap image = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        LocalImageLoader loader = new LocalImageLoader(app.getAssets(), queue, (path, size) -> { decodes.incrementAndGet(); return image; });
        try {
            ImageView first = new ImageView(app), second = new ImageView(app); loader.bind(first, "pasta"); loader.bind(second, "pasta");
            assertEquals(1, queue.pending.size()); queue.drain(); assertEquals(1, decodes.get());
            assertSame(image, ((BitmapDrawable) first.getDrawable()).getBitmap()); assertSame(image, ((BitmapDrawable) second.getDrawable()).getBitmap());
            loader.bind(first, "pasta"); loader.bind(new ImageView(app), "pasta"); assertTrue(queue.pending.isEmpty()); assertEquals(1, decodes.get());
        } finally { loader.close(); }
    }
    @Test public void recycledRowsSkipStaleQueuedDecodesAndOnlyApplyTheirNewImage() {
        var app = RuntimeEnvironment.getApplication(); Queue queue = new Queue(); List<String> decoded = new ArrayList<>();
        Bitmap image = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        LocalImageLoader loader = new LocalImageLoader(app.getAssets(), queue, (path, size) -> { decoded.add(path); return image; });
        try {
            ImageView view = new ImageView(app); loader.bind(view, "old"); loader.bind(view, "new"); queue.drain();
            assertEquals(Collections.singletonList("new"), decoded); assertEquals("new@300", view.getTag()); assertSame(image, ((BitmapDrawable) view.getDrawable()).getBitmap());
        } finally { loader.close(); }
    }
    @Test public void closingCancelsPendingWorkAndNeverStartsAnotherDecode() {
        var app = RuntimeEnvironment.getApplication(); Queue queue = new Queue(); AtomicInteger decodes = new AtomicInteger();
        LocalImageLoader loader = new LocalImageLoader(app.getAssets(), queue, (path, size) -> { decodes.incrementAndGet(); return null; });
        loader.bind(new ImageView(app), "pasta"); loader.close(); loader.bind(new ImageView(app), "ramen"); queue.drain();
        assertEquals(0, decodes.get()); assertTrue(queue.isShutdown());
    }
    @Test public void aHiddenPhotoDoesNotDecodeUntilItBecomesVisible() {
        var activity = Robolectric.buildActivity(android.app.Activity.class).setup();
        Queue queue = new Queue(); AtomicInteger decodes = new AtomicInteger();
        Bitmap bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888);
        LocalImageLoader loader = new LocalImageLoader(activity.get().getAssets(), queue, (path, size) -> { decodes.incrementAndGet(); return bitmap; });
        try {
            android.widget.FrameLayout frame = new android.widget.FrameLayout(activity.get()); ImageView photo = new ImageView(activity.get());
            frame.addView(photo, new android.widget.FrameLayout.LayoutParams(80, 80)); photo.setVisibility(android.view.View.GONE); activity.get().setContentView(frame);
            loader.bindWhenVisible(photo, "step", 600); frame.measure(android.view.View.MeasureSpec.makeMeasureSpec(200, 1073741824), android.view.View.MeasureSpec.makeMeasureSpec(200, 1073741824));
            frame.layout(0, 0, 200, 200); frame.getViewTreeObserver().dispatchOnPreDraw(); assertTrue(queue.pending.isEmpty());
            photo.setVisibility(android.view.View.VISIBLE); frame.measure(android.view.View.MeasureSpec.makeMeasureSpec(200, 1073741824), android.view.View.MeasureSpec.makeMeasureSpec(200, 1073741824));
            frame.layout(0, 0, 200, 200); frame.getViewTreeObserver().dispatchOnPreDraw(); assertEquals(1, queue.pending.size());
            queue.drain(); assertEquals(1, decodes.get()); assertSame(bitmap, ((BitmapDrawable) photo.getDrawable()).getBitmap());
        } finally { loader.close(); activity.pause().stop().destroy(); }
    }
}
