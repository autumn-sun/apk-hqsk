package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.os.Bundle;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.data.model.Recipe;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.*;
import java.util.List;

public abstract class RecipeListScreen extends RecipeScreen {
    protected ListView list;
    protected RecipeListAdapter adapter;
    private RecipeGridAdapter gridAdapter;
    private TextView empty;
    public RecipeListScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state);
    }
    protected void createList(int emptyText) {
        createList(emptyText, false);
    }
    protected void createGrid(int emptyText) { createList(emptyText, true); }
    private void createList(int emptyText, boolean grid) {
        list = findViewById(R.id.recipe_list); empty = findViewById(R.id.recipe_list_empty); empty.setText(emptyText);
        if (grid) {
            gridAdapter = new RecipeGridAdapter(getContext(), images, recipe -> navigator.open(new RecipeRoute(RecipeRoute.Page.DETAIL, recipe.id)));
        } else { adapter = new RecipeListAdapter(getContext(), images); }
        list.setEmptyView(empty);
        if (!grid) list.setOnItemClickListener((parent, view, position, id) -> navigator.open(new RecipeRoute(RecipeRoute.Page.DETAIL, adapter.getItem(position).id)));
    }
    protected void showRecipes(List<Recipe> recipes) {
        BaseAdapter rows = gridAdapter != null ? gridAdapter : adapter;
        if (gridAdapter != null) gridAdapter.submit(recipes); else adapter.submit(recipes);
        // Install after headers exist, so ListView observes the final wrapper and updates its empty state.
        if (list.getAdapter() == null) list.setAdapter(rows);
    }
    protected void restoreList() { list.post(() -> list.setSelectionFromTop(state.getInt("list_position"), state.getInt("list_offset"))); }
    @Override public Bundle saveState() {
        Bundle result = super.saveState(); result.putInt("list_position", list.getFirstVisiblePosition());
        result.putInt("list_offset", list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop()); return result;
    }
}
