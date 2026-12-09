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
        addView(ui.hero(R.string.recipe_category_title, R.string.recipe_category_subtitle));
        LinearLayout groupArea = ui.column(); groupArea.setPadding(ui.dp(16), ui.dp(16), ui.dp(16), 0);
        LinearLayout groups = ui.row(); groups.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4)); groups.setBackgroundResource(R.drawable.recipe_card);
        for (int i = 0; i < TITLES.length; i++) {
            final int group = i; Button button = ui.button(TITLES[i], () -> selectGroup(group)); groupButtons[i] = button;
            button.setTextSize(12); button.setMinWidth(0); button.setMinimumWidth(0); button.setMinHeight(0); button.setMinimumHeight(0);
            LayoutParams size = new LayoutParams(0, ui.dp(44), 1); size.leftMargin = ui.dp(2); size.rightMargin = ui.dp(2); groups.addView(button, size);
        }
        groupArea.addView(groups); addView(groupArea); createGrid(R.string.recipe_no_results);
        LinearLayout intro = ui.column(), card = ui.card(), heading = ui.row();
        title = ui.text("", 17, true); heading.addView(title, new LayoutParams(0, -2, 1)); count = ui.muted("", 12); heading.addView(count); card.addView(heading);
        tags = new FlowLayout(context); ui.add(card, tags, 14);
        toggle = ui.text("", 13, true); toggle.setTextColor(ui.color(R.color.recipe_accent)); toggle.setGravity(Gravity.CENTER); toggle.setMinHeight(ui.dp(44));
        toggle.setBackground(ui.background(0x00ffffff)); toggle.setFocusable(true); toggle.setOnClickListener(v -> {
            expanded[selectedGroup] = !expanded[selectedGroup]; renderGroup();
        }); ui.add(card, toggle, 8); intro.addView(card);
        ui.add(intro, ui.text(R.string.recipe_popular, 20, true), 24); ui.space(intro, 16); list.addHeaderView(intro, null, false);
        showRecipes(data.catalog.all().subList(0, Math.min(6, data.catalog.all().size()))); renderGroup(); restoreList();
    }
    private void selectGroup(int group) {
        if (selectedGroup == group) return;
        selectedGroup = group; renderGroup(); list.setSelection(0);
    }
    private void renderGroup() {
        for (int i = 0; i < groupButtons.length; i++) {
            ui.select(groupButtons[i], i == selectedGroup); groupButtons[i].setPadding(ui.dp(4), 0, ui.dp(4), 0);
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
