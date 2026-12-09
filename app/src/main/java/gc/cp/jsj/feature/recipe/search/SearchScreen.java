package gc.cp.jsj.feature.recipe.search;

import android.content.Context;
import android.os.Bundle;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.*;

public final class SearchScreen extends RecipeListScreen {
    private final EditText input;
    private final LinearLayout recent;
    private final TextView count, noResults;
    private String query;
    public SearchScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state, String initialQuery) {
        super(context, data, navigator, images, state); header(R.string.recipe_search, true);
        query = this.state.getString("query", initialQuery);
        LinearLayout searchArea = ui.column(); searchArea.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(8));
        RecipeSearchBar searchBar = new RecipeSearchBar(context, true, this.state.getString("draft", query), this::search);
        input = searchBar.input(); searchArea.addView(searchBar); addView(searchArea);
        createGrid(R.string.recipe_no_results);
        LinearLayout intro = ui.column(); recent = ui.column(); intro.addView(recent); renderRecent();
        LinearLayout hot = ui.card(); hot.addView(ui.text(R.string.recipe_search_hot, 17, true)); FlowLayout tags = new FlowLayout(context);
        for (String keyword : getResources().getStringArray(R.array.recipe_hot_searches)) tags.addView(ui.chip(keyword, true, () -> search(keyword)));
        ui.add(hot, tags, 14); ui.add(intro, hot, 16);
        count = ui.text("", 18, true); ui.add(intro, count, 24); noResults = ui.muted(context.getText(R.string.recipe_no_results), 15);
        ui.add(intro, noResults, 20); ui.space(intro, 16); list.addHeaderView(intro, null, false);
        if (state == null && !query.isEmpty()) { data.library.search(query); saveLibrary(); renderRecent(); }
        renderResults(); restoreList();
    }
    private void search(String value) {
        query = value.trim(); input.setText(query); input.setSelection(input.length());
        data.library.search(query); saveLibrary(); renderRecent(); renderResults(); list.setSelection(0);
        InputMethodManager keyboard = (InputMethodManager) getContext().getSystemService(Context.INPUT_METHOD_SERVICE);
        if (keyboard != null) keyboard.hideSoftInputFromWindow(input.getWindowToken(), 0); input.clearFocus();
    }
    private void renderRecent() {
        recent.removeAllViews(); if (data.library.searches().isEmpty()) return;
        LinearLayout card = ui.card(), title = ui.row();
        title.addView(ui.text(R.string.recipe_search_history, 17, true), new LayoutParams(0, -2, 1));
        title.addView(ui.iconButton(R.drawable.ic_recipe_delete, R.string.recipe_clear, () -> ui.confirm(R.string.recipe_search_history, () -> {
            data.library.clearSearches(); saveLibrary(); renderRecent();
        })), new LayoutParams(ui.dp(44), ui.dp(44))); card.addView(title);
        FlowLayout tags = new FlowLayout(getContext());
        for (String keyword : data.library.searches()) tags.addView(ui.chip(keyword, false, () -> search(keyword)));
        ui.add(card, tags, 8); recent.addView(card);
    }
    private void renderResults() {
        var results = data.catalog.search(query); showRecipes(results);
        count.setText(query.isEmpty() ? getContext().getText(R.string.recipe_browse_title) : getContext().getString(R.string.recipe_result_count, results.size()));
        noResults.setVisibility(results.isEmpty() ? VISIBLE : GONE);
    }
    @Override public Bundle saveState() {
        Bundle result = super.saveState(); result.putString("query", query); result.putString("draft", input.getText().toString()); return result;
    }
}
