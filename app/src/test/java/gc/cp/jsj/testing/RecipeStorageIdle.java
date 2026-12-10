package gc.cp.jsj.testing;

import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import org.robolectric.util.ReflectionHelpers;

/** Finish pending database work before Robolectric disposes its native SQLite runtime. */
public final class RecipeStorageIdle {
    private RecipeStorageIdle() {}
    public static void await() throws Exception {
        ExecutorService worker = ReflectionHelpers.getStaticField(RecipeRepository.class, "STORAGE_WORKER");
        worker.submit(() -> {}).get(15, TimeUnit.SECONDS);
    }
}
