package gc.cp.jsj.feature.recipe.history;

import android.content.Context;
import android.os.Bundle;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.RecipeNavigator;

public final class HistoryScreen extends RecipeListScreen {
    public HistoryScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_history);
        android.widget.FrameLayout toolbar = header(R.string.recipe_history, true);
        ui.toolbarAction(toolbar, R.drawable.ic_recipe_delete, R.string.recipe_clear,
                () -> ui.confirm(R.string.recipe_history, () -> { data.library.clearHistory(); saveLibrary(); showRecipes(data.catalog.byIds(data.library.history())); }));
        createList(R.string.recipe_no_saved); showRecipes(data.catalog.byIds(data.library.history())); restoreList();
    }
}
