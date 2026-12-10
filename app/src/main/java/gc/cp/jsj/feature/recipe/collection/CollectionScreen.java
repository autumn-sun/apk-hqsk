package gc.cp.jsj.feature.recipe.collection;

import android.content.Context;
import android.os.Bundle;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.RecipeNavigator;

public final class CollectionScreen extends RecipeListScreen {
    public CollectionScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_collection);
        android.widget.FrameLayout toolbar = header(R.string.recipe_collection, true);
        ui.toolbarAction(toolbar, R.drawable.ic_recipe_delete, R.string.recipe_clear,
                () -> ui.confirm(R.string.recipe_collection, () -> { data.library.clearFavorites(); saveLibrary(); refresh(); }));
        createList(R.string.recipe_no_saved); refresh(); restoreList();
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            String recipeId = adapter.getItem(position).id;
            new android.app.AlertDialog.Builder(context).setTitle(adapter.getItem(position).title)
                    .setItems(new String[]{context.getString(R.string.recipe_delete)}, (d, which) -> {
                        data.library.toggleFavorite(recipeId); saveLibrary(); refresh();
                    }).show(); return true;
        });
    }
    private void refresh() { showRecipes(data.catalog.byIds(data.library.favorites())); }
}
