package gc.cp.jsj.feature.recipe.category;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.*;
import gc.cp.jsj.feature.recipe.navigation.*;
import java.util.List;

/** One category group at a time; long groups start with a small, expandable tag preview. */
public final class CategoryScreen extends RecipeListScreen {
    public static final int PREVIEW_TAG_COUNT = 8;
    private static final int[] TITLES = {R.string.recipe_category_tag, R.string.recipe_category_efficacy,
            R.string.recipe_category_nutrition, R.string.recipe_category_target};
    private final Button[] groupButtons = new Button[TITLES.length];
    private final boolean[] expanded;
    private final FlowLayout tags;
    private final TextView title, count, toggle;
    private int selectedGroup;

    public CategoryScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state);
        selectedGroup = Math.max(0, Math.min(TITLES.length - 1, this.state.getInt("selected_group")));
        boolean[] saved = this.state.getBooleanArray("expanded_groups");
        expanded = saved != null && saved.length == TITLES.length ? saved.clone() : new boolean[TITLES.length];
        inflate(R.layout.recipe_screen_category); ui.bindHero(this, R.string.recipe_category_title, R.string.recipe_category_subtitle);
        int[] ids = {R.id.recipe_group_tag, R.id.recipe_group_efficacy, R.id.recipe_group_nutrition, R.id.recipe_group_target};
        for (int i = 0; i < ids.length; i++) { final int group = i; groupButtons[i] = findViewById(ids[i]); groupButtons[i].setOnClickListener(v -> selectGroup(group)); }
        createGrid(R.string.recipe_no_results);
        android.view.View intro = android.view.LayoutInflater.from(context).inflate(R.layout.recipe_header_category, list, false);
        title = intro.findViewById(R.id.recipe_category_heading); count = intro.findViewById(R.id.recipe_category_count);
        tags = intro.findViewById(R.id.recipe_category_tags); toggle = intro.findViewById(R.id.recipe_category_toggle);
        toggle.setOnClickListener(v -> { expanded[selectedGroup] = !expanded[selectedGroup]; renderGroup(); });
        list.addHeaderView(intro, null, false);
        showRecipes(data.catalog.all().subList(0, Math.min(6, data.catalog.all().size()))); renderGroup(); restoreList();
    }
    private void selectGroup(int group) {
        if (selectedGroup == group) return;
        selectedGroup = group; renderGroup(); list.setSelection(0);
    }
    private void renderGroup() {
        for (int i = 0; i < groupButtons.length; i++) {
            ui.select(groupButtons[i], i == selectedGroup);
        }
        List<String> values = data.catalog.categories(RecipeCatalog.Category.values()[selectedGroup]);
        title.setText(TITLES[selectedGroup]); count.setText(getContext().getString(R.string.recipe_category_count, values.size())); tags.removeAllViews();
        int visible = expanded[selectedGroup] ? values.size() : Math.min(PREVIEW_TAG_COUNT, values.size());
        for (int i = 0; i < visible; i++) {
            String tag = values.get(i); tags.addView(ui.chip(tag, false, () -> navigator.open(new RecipeRoute(RecipeRoute.Page.SEARCH, tag))));
        }
        toggle.setVisibility(values.size() > PREVIEW_TAG_COUNT ? VISIBLE : GONE);
        toggle.setText(expanded[selectedGroup] ? R.string.recipe_category_collapse : R.string.recipe_category_expand);
    }
    @Override public Bundle saveState() {
        Bundle saved = super.saveState(); saved.putInt("selected_group", selectedGroup); saved.putBooleanArray("expanded_groups", expanded.clone()); return saved;
    }
}
