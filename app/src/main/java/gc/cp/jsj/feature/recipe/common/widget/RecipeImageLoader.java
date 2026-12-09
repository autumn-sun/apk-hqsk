package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import gc.cp.jsj.feature.recipe.data.remote.RecipeImageStore;
import gc.cp.jsj.logging.AppLog;
import java.lang.ref.WeakReference;
import java.util.*;
import java.util.concurrent.*;

/** Network images: deduplicated background loading, bounded caches and visible-only step photos. */
public final class RecipeImageLoader implements AutoCloseable {
    public interface Decoder { Bitmap decode(String path, int maximumSize) throws java.io.IOException; }
    private static final class Request {
        final String key, path;
        final int size;
        final List<WeakReference<ImageView>> targets = new ArrayList<>();
        volatile boolean cancelled;
        Request(String key, String path, int size) { this.key = key; this.path = path; this.size = size; }
    }
    private final RecipeImageStore store;
    private final ExecutorService worker;
    private final Decoder decoder;
    private final Handler main = new Handler(Looper.getMainLooper());
    // UI-thread ownership; workers only read the volatile cancellation flag.
    private final Map<String, Request> requests = new HashMap<>();
    private final WeakHashMap<ImageView, Request> owners = new WeakHashMap<>();
    private volatile boolean closed;
    private final LruCache<String, Bitmap> cache = new LruCache<>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getAllocationByteCount(); }
    };
    public RecipeImageLoader(Context context) {
        this(new RecipeImageStore(context.getApplicationContext().getCacheDir()), Executors.newFixedThreadPool(2), null);
    }
    public RecipeImageLoader(ExecutorService worker, Decoder decoder) {
        this(null, worker, Objects.requireNonNull(decoder));
    }
    private RecipeImageLoader(RecipeImageStore store, ExecutorService worker, Decoder decoder) {
        this.store = store; this.worker = worker; this.decoder = decoder == null ? this::decode : decoder;
    }
    public void bind(ImageView view, String path) { bind(view, path, 300); }
    public void bind(ImageView view, String path, int maximumSize) {
        if (closed) return;
        String key = path + "@" + maximumSize;
        if (key.equals(view.getTag()) && (view.getDrawable() instanceof BitmapDrawable || owners.containsKey(view))) return;
        release(view); view.setTag(key); view.setImageDrawable(null); placeholder(view);
        if (path.isEmpty()) return;
        Bitmap hit = cache.get(key);
        if (hit != null) { view.setImageBitmap(hit); return; }
        Request request = requests.get(key);
        if (request == null) {
            request = new Request(key, path, maximumSize); requests.put(key, request);
            request.targets.add(new WeakReference<>(view)); owners.put(view, request);
            Request job = request; worker.execute(() -> load(job));
        } else { request.targets.add(new WeakReference<>(view)); owners.put(view, request); }
    }
    private void release(ImageView view) {
        Request previous = owners.remove(view); if (previous == null) return;
        previous.targets.removeIf(reference -> reference.get() == null || reference.get() == view);
        if (previous.targets.isEmpty()) { previous.cancelled = true; requests.remove(previous.key, previous); }
    }
    private void load(Request request) {
        if (closed || request.cancelled) return;
        Bitmap bitmap = cache.get(request.key);
        if (bitmap == null) {
            try { bitmap = decoder.decode(request.path, request.size); }
            catch (java.io.IOException error) {
                if (!closed && !request.cancelled) AppLog.w(AppLog.Category.RECIPE_IMAGE, "image.load",
                        "url=" + request.path + " reason=" + error.getMessage());
            }
            if (bitmap != null && !closed && !request.cancelled) cache.put(request.key, bitmap);
        }
        Bitmap result = bitmap;
        main.post(() -> {
            if (closed || requests.get(request.key) != request) return;
            requests.remove(request.key);
            for (WeakReference<ImageView> reference : request.targets) {
                ImageView view = reference.get();
                if (view != null && owners.get(view) == request) {
                    owners.remove(view);
                    if (request.key.equals(view.getTag()) && result != null) view.setImageBitmap(result);
                }
            }
        });
    }
    private Bitmap decode(String path, int maximumSize) throws java.io.IOException {
        byte[] bytes = store.load(path);
        BitmapFactory.Options options = new BitmapFactory.Options(); options.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            store.discard(path); throw new java.io.IOException("Image data cannot be decoded");
        }
        options.inSampleSize = 1;
        while (Math.max(options.outWidth, options.outHeight) / (options.inSampleSize * 2) >= maximumSize) options.inSampleSize *= 2;
        options.inJustDecodeBounds = false;
        Bitmap bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
        if (bitmap == null) { store.discard(path); throw new java.io.IOException("Image data cannot be decoded"); }
        return bitmap;
    }
    private void placeholder(ImageView view) {
        if (view.getBackground() == null) view.setBackgroundResource(gc.cp.jsj.R.drawable.recipe_image_tile);
        view.setClipToOutline(true);
    }
    /** Step photos start decoding only when they enter the visible part of the scroll view. */
    public void bindWhenVisible(ImageView view, String path, int maximumSize) {
        if (closed) return;
        release(view); view.setImageDrawable(null); placeholder(view);
        final class Deferred implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
            private ViewTreeObserver observer;
            private final Rect visible = new Rect();
            void observe() { observer = view.getViewTreeObserver(); observer.addOnPreDrawListener(this); }
            void stopObserving() {
                if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this); observer = null;
            }
            void finish() { stopObserving(); view.removeOnAttachStateChangeListener(this); }
            @Override public void onViewAttachedToWindow(View ignored) { observe(); }
            @Override public void onViewDetachedFromWindow(View ignored) { stopObserving(); }
            @Override public boolean onPreDraw() {
                if (closed || view.getTag() != this) finish();
                else if (view.isShown() && view.getGlobalVisibleRect(visible)) { finish(); bind(view, path, maximumSize); }
                return true;
            }
        }
        Deferred deferred = new Deferred(); view.setTag(deferred); view.addOnAttachStateChangeListener(deferred);
        if (view.isAttachedToWindow()) deferred.observe();
    }
    @Override public void close() {
        if (closed) return; closed = true;
        for (Request request : requests.values()) request.cancelled = true;
        requests.clear(); owners.clear(); worker.shutdownNow(); cache.evictAll();
    }
}
