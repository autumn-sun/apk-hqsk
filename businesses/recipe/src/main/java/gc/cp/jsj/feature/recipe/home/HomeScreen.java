package gc.cp.jsj.feature.recipe.home;

import android.content.Context;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import androidx.recyclerview.widget.RecyclerView;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.*;
import gc.cp.jsj.feature.recipe.navigation.*;
import java.util.*;

public final class HomeScreen extends RecipeListScreen {
    private String selected;
    private final List<String> labels = new ArrayList<>();
    private RecipeTagAdapter tags;
    private final RecyclerView filters;
    private final TextView count;
    private boolean bound;
    public HomeScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_home);
        selected = this.state.getString("tag", ""); ui.bindHero(this, R.string.app_name, R.string.recipe_subtitle);
        ((RecipeSearchBar) findViewById(R.id.recipe_home_search)).bind(false, "", keyword -> navigator.open(new RecipeRoute(RecipeRoute.Page.SEARCH)));
        filters = findViewById(R.id.recipe_home_tags); createGrid(R.string.loading);
        View title = LayoutInflater.from(context).inflate(R.layout.recipe_header_home, list, false);
        count = title.findViewById(R.id.recipe_home_count); list.addHeaderView(title, null, false); bindCatalog();
    }
    /** Inflate the fixed page while the repository loads; populate its adapter only after data is available. */
    private void bindCatalog() {
        if (bound || data.catalog == null) return; bound = true;
        ((TextView) findViewById(R.id.recipe_list_empty)).setText(R.string.recipe_no_results);
        labels.add(""); labels.addAll(data.catalog.categories(RecipeCatalog.Category.TAG));
        int selectedIndex = Math.max(0, labels.indexOf(selected)); selected = labels.get(selectedIndex);
        List<String> display = new ArrayList<>(labels); display.set(0, getContext().getString(R.string.recipe_all));
        tags = new RecipeTagAdapter(filters, display, selectedIndex, this::select); filters.scrollToPosition(selectedIndex);
        count.setText(getContext().getString(R.string.recipe_all_recipes, data.catalog.all().size()));
        showRecipes(data.catalog.filter(RecipeCatalog.Category.TAG, selected)); restoreList();
    }
    @Override public void onShown() { bindCatalog(); }
    private void select(int index) {
        String tag = labels.get(index); if (selected.equals(tag)) return;
        selected = tag; tags.select(index); showRecipes(data.catalog.filter(RecipeCatalog.Category.TAG, selected)); list.setSelection(0);
    }
    @Override public Bundle saveState() { Bundle saved = super.saveState(); saved.putString("tag", selected); return saved; }
}
