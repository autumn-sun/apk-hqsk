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
        FrameLayout frame = new FrameLayout(getContext()); list = new ListView(getContext());
        list.setDivider(new android.graphics.drawable.ColorDrawable(ui.color(R.color.recipe_paper)));
        list.setDividerHeight(ui.dp(14)); list.setClipToPadding(false); list.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), ui.dp(24));
        list.setSelector(android.R.color.transparent); list.setVerticalScrollBarEnabled(false);
        if (grid) {
            gridAdapter = new RecipeGridAdapter(getContext(), images, recipe -> navigator.open(new RecipeRoute(RecipeRoute.Page.DETAIL, recipe.id)));
            list.setAdapter(gridAdapter);
        } else { adapter = new RecipeListAdapter(getContext(), images); list.setAdapter(adapter); }
        empty = ui.text(emptyText, 16, false); empty.setGravity(android.view.Gravity.CENTER); empty.setPadding(ui.dp(24), 0, ui.dp(24), 0);
        frame.addView(list, new FrameLayout.LayoutParams(-1, -1)); frame.addView(empty, new FrameLayout.LayoutParams(-1, -1));
        list.setEmptyView(empty); addView(frame, new LayoutParams(-1, 0, 1));
        if (!grid) list.setOnItemClickListener((parent, view, position, id) -> navigator.open(new RecipeRoute(RecipeRoute.Page.DETAIL, adapter.getItem(position).id)));
    }
    protected void showRecipes(List<Recipe> recipes) { if (gridAdapter != null) gridAdapter.submit(recipes); else adapter.submit(recipes); }
    protected void restoreList() { list.post(() -> list.setSelectionFromTop(state.getInt("list_position"), state.getInt("list_offset"))); }
    @Override public Bundle saveState() {
        Bundle result = super.saveState(); result.putInt("list_position", list.getFirstVisiblePosition());
        result.putInt("list_offset", list.getChildCount() == 0 ? 0 : list.getChildAt(0).getTop()); return result;
    }
}
