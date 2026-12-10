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
    private final android.view.View recent;
    private final FlowLayout recentTags;
    private final TextView count, noResults;
    private String query;
    public SearchScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state, String initialQuery) {
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_search); header(R.string.recipe_search, true);
        query = this.state.getString("query", initialQuery);
        RecipeSearchBar searchBar = findViewById(R.id.recipe_search_bar); searchBar.bind(true, this.state.getString("draft", query), this::search);
        input = searchBar.input(); createGrid(R.string.recipe_no_results);
        android.view.View intro = android.view.LayoutInflater.from(context).inflate(R.layout.recipe_header_search, list, false);
        recent = intro.findViewById(R.id.recipe_search_recent); recentTags = intro.findViewById(R.id.recipe_search_recent_tags);
        intro.findViewById(R.id.recipe_search_clear).setOnClickListener(v -> ui.confirm(R.string.recipe_search_history, () -> { data.library.clearSearches(); saveLibrary(); renderRecent(); }));
        FlowLayout tags = intro.findViewById(R.id.recipe_search_hot_tags);
        for (String keyword : getResources().getStringArray(R.array.recipe_hot_searches)) tags.addView(ui.chip(keyword, true, () -> search(keyword)));
        count = intro.findViewById(R.id.recipe_search_count); noResults = intro.findViewById(R.id.recipe_search_no_results);
        list.addHeaderView(intro, null, false); renderRecent();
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
        recent.setVisibility(data.library.searches().isEmpty() ? GONE : VISIBLE); recentTags.removeAllViews();
        for (String keyword : data.library.searches()) recentTags.addView(ui.chip(keyword, false, () -> search(keyword)));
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
