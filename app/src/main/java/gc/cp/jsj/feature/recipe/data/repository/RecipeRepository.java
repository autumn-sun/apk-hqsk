package gc.cp.jsj.feature.recipe.data.repository;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import gc.cp.jsj.feature.recipe.data.local.RecipeDatabase;
import gc.cp.jsj.feature.recipe.data.local.RecipePreferences;
import gc.cp.jsj.feature.recipe.data.model.LibraryState;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.logging.OperationTimer;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Disk reads and ordered immutable writes stay off the UI thread. */
public final class RecipeRepository implements AutoCloseable {
    // Shared ordering prevents an Activity recreation from reading before the old Activity's last save.
    private static final ExecutorService STORAGE_WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "recipe-storage"); thread.setDaemon(true); return thread;
    });
    private final Context context;
    private final RecipeDatabase database;
    private final Handler main = new Handler(Looper.getMainLooper());
    private boolean closed;
    public RecipeCatalog catalog;
    public LibraryState library;
    public final RecipePreferences preferences;

    public RecipeRepository(Context context) {
        this.context = context.getApplicationContext();
        database = new RecipeDatabase(context); preferences = new RecipePreferences(context);
    }
    public void load(Runnable success, Consumer<Throwable> failure) {
        long queuedAt = OperationTimer.now();
        STORAGE_WORKER.execute(() -> {
            OperationTimer.queue(AppLog.Category.RECIPE, "content.storage.queue", queuedAt);
            OperationTimer timer = OperationTimer.start(AppLog.Category.RECIPE, "content.storage");
            try {
                String json;
                try (var input = context.getAssets().open("recipe/data.json")) {
                    java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
                    byte[] buffer = new byte[8192]; int count;
                    while ((count = input.read(buffer)) != -1) bytes.write(buffer, 0, count);
                    json = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
                }
                timer.mark("asset.read");
                OperationTimer parsing = OperationTimer.start(AppLog.Category.RECIPE, "catalog.parse");
                org.json.JSONObject decoded = new org.json.JSONObject(json);
                parsing.mark("json.decode");
                RecipeCatalog loaded = new RecipeCatalog(decoded);
                parsing.mark("models.build");
                timer.mark("catalog.parse");
                String document = database.load();
                timer.mark("database.read");
                LibraryState saved = LibraryState.fromJson(document);
                timer.mark("library.parse");
                long postedAt = OperationTimer.now();
                main.post(() -> { if (!closed) {
                    OperationTimer.queue(AppLog.Category.RECIPE, "content.ui.queue", postedAt);
                    catalog = loaded; library = saved; success.run();
                } });
            } catch (Exception error) {
                AppLog.w(AppLog.Category.RECIPE, "library.load", "Local content could not be loaded", error);
                main.post(() -> { if (!closed) failure.accept(error); });
            }
        });
    }
    public void save(Consumer<Throwable> failure) {
        save(() -> {}, failure);
    }
    public void save(Runnable success, Consumer<Throwable> failure) {
        LibraryState snapshot = library.copy();
        STORAGE_WORKER.execute(() -> {
            try {
                database.save(snapshot.toJson());
                main.post(() -> { if (!closed) success.run(); });
            }
            catch (RuntimeException error) {
                AppLog.w(AppLog.Category.RECIPE, "library.save", "Local data could not be saved", error);
                main.post(() -> { if (!closed) failure.accept(error); });
            }
        });
    }
    @Override public void close() {
        if (closed) return;
        closed = true; STORAGE_WORKER.execute(database::close);
    }
}
