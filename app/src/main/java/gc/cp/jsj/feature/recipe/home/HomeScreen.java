package gc.cp.jsj.feature.recipe.home;

import android.content.Context;
import android.os.Bundle;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.*;
import gc.cp.jsj.feature.recipe.navigation.*;

public final class HomeScreen extends RecipeListScreen {
    private String selected;
    private final LinearLayout filters;
    private final java.util.Map<String, TextView> tagViews = new java.util.LinkedHashMap<>();
    public HomeScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state);
        selected = this.state.getString("tag", "");
        LinearLayout hero = ui.hero(R.string.app_name, R.string.recipe_subtitle);
        ui.add(hero, new RecipeSearchBar(context, false, "", keyword -> navigator.open(new RecipeRoute(RecipeRoute.Page.SEARCH))), 18);
        addView(hero);
        filters = ui.column(); filters.setPadding(ui.dp(16), ui.dp(16), ui.dp(8), 0); addView(filters);
        createGrid(R.string.recipe_no_results);
        LinearLayout title = ui.column(); title.addView(ui.text(R.string.recipe_browse_title, 20, true));
        ui.add(title, ui.muted(context.getString(R.string.recipe_all_recipes, data.catalog.all().size()), 12), 6); ui.space(title, 18);
        list.addHeaderView(title, null, false); createFilters(); showRecipes(data.catalog.filter(RecipeCatalog.Category.TAG, selected)); restoreList();
    }
    private void createFilters() {
        LinearLayout tags = ui.row();
        tagViews.put("", ui.chip(getContext().getString(R.string.recipe_all), selected.isEmpty(), () -> select("")));
        for (String label : data.catalog.categories(RecipeCatalog.Category.TAG)) tagViews.put(label, ui.chip(label, label.equals(selected), () -> select(label)));
        for (TextView tag : tagViews.values()) tags.addView(tag);
        filters.addView(ui.chips(tags));
    }
    private void select(String tag) {
        if (selected.equals(tag)) return;
        ui.selectChip(tagViews.get(selected), false); selected = tag; ui.selectChip(tagViews.get(selected), true);
        showRecipes(data.catalog.filter(RecipeCatalog.Category.TAG, selected)); list.setSelection(0);
    }
    @Override public Bundle saveState() { Bundle saved = super.saveState(); saved.putString("tag", selected); return saved; }
}
