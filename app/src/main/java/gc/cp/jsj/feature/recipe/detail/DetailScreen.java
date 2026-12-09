package gc.cp.jsj.feature.recipe.detail;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.model.Recipe;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.*;
import java.util.ArrayList;

public final class DetailScreen extends RecipeScreen {
    private ScrollView scroll;
    private final ArrayList<CheckBox> ingredientChecks = new ArrayList<>();
    private int section;
    public DetailScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state, String id) {
        super(context, data, navigator, images, state); header(R.string.recipe_detail_title, true);
        Recipe recipe = data.catalog.find(id);
        if (recipe == null) { addView(ui.text(R.string.recipe_no_results, 16, false)); return; }
        data.library.visit(id); saveLibrary();
        LinearLayout content = ui.column(); ui.padded(content);
        FrameLayout coverFrame = new FrameLayout(context);
        ImageView cover = new RoundedImageView(context); cover.setScaleType(ImageView.ScaleType.CENTER_CROP); cover.setContentDescription(recipe.title);
        coverFrame.addView(cover, new FrameLayout.LayoutParams(-1, -1)); images.bind(cover, recipe.image, 1024);
        TextView cuisine = ui.text(recipe.cuisine, 12, true); cuisine.setTextColor(0xffffffff); cuisine.setPadding(ui.dp(12), ui.dp(7), ui.dp(12), ui.dp(7));
        cuisine.setBackground(ui.background(0xe6e9843e)); FrameLayout.LayoutParams badge = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
        badge.leftMargin = ui.dp(12); badge.topMargin = ui.dp(12); coverFrame.addView(cuisine, badge);
        content.addView(coverFrame, new LayoutParams(-1, ui.dp(206))); ui.add(content, ui.text(recipe.title, 24, true), 20);
        LinearLayout statistics = ui.row(); statistics.setBackgroundResource(R.drawable.recipe_card); statistics.setPadding(ui.dp(8), ui.dp(18), ui.dp(8), ui.dp(18));
        statistic(statistics, R.string.recipe_prep_label, recipe.prepTime); statistic(statistics, R.string.recipe_cook_label, recipe.cookTime); statistic(statistics, R.string.recipe_servings_label, recipe.servings);
        ui.add(content, statistics, 18);
        LinearLayout tabs = ui.row(); tabs.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4)); tabs.setBackgroundResource(R.drawable.recipe_card); ui.add(content, tabs, 20);
        LinearLayout ingredients = ui.card(), steps = ui.column(), tips = ui.card();
        boolean[] checked = this.state.getBooleanArray("ingredients_checked");
        for (int i = 0; i < recipe.ingredients.size(); i++) {
            Recipe.Ingredient item = recipe.ingredients.get(i);
            CheckBox box = new CheckBox(context); box.setText(context.getString(R.string.recipe_ingredient_description, item.name(), item.amount()));
            box.setTextSize(15); box.setTextColor(ui.color(R.color.recipe_ink)); box.setMinHeight(ui.dp(58)); box.setPadding(0, ui.dp(10), 0, ui.dp(10));
            box.setButtonTintList(android.content.res.ColorStateList.valueOf(ui.color(R.color.recipe_accent)));
            box.setChecked(checked != null && i < checked.length && checked[i]); ingredientChecks.add(box); ingredients.addView(box);
        }
        ui.add(ingredients, ui.button(R.string.recipe_add_ingredients, () -> {
            for (Recipe.Ingredient item : recipe.ingredients) data.library.addShopping(item.name() + " " + item.amount(), "其他");
            saveLibrary(); ui.toast(R.string.recipe_ingredients_added);
        }), 18);
        Runnable buildSteps = () -> {
            if (steps.getChildCount() != 0) return;
            for (int i = 0; i < recipe.steps.size(); i++) {
            Recipe.Step item = recipe.steps.get(i); LinearLayout card = ui.card();
            TextView number = ui.text(context.getString(R.string.recipe_step_number, i + 1), 17, true); number.setTextColor(ui.color(R.color.recipe_accent)); card.addView(number);
            ui.add(card, ui.text(item.instruction(), 15, false), 12);
            if (!item.image().isEmpty()) {
                ImageView photo = new RoundedImageView(context); photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                photo.setContentDescription(context.getString(R.string.recipe_step_number, i + 1));
                LayoutParams size = new LayoutParams(-1, ui.dp(180)); size.topMargin = ui.dp(16); card.addView(photo, size); images.bindWhenVisible(photo, item.image(), 1024);
            }
            ui.add(steps, card, i == 0 ? 0 : 16);
        }
        };
        tips.addView(ui.text(R.string.recipe_tips, 18, true)); for (String tip : recipe.tips) ui.add(tips, ui.text("• " + tip, 15, false), 16);
        Button foodTab = ui.button(R.string.recipe_ingredients, () -> {}), stepTab = ui.button(R.string.recipe_steps, () -> {}), tipsTab = ui.button(R.string.recipe_tips_tab, () -> {});
        for (Button tab : new Button[]{foodTab, stepTab, tipsTab}) {
            LayoutParams size = new LayoutParams(0, ui.dp(44), 1); size.leftMargin = ui.dp(2); size.rightMargin = ui.dp(2); tabs.addView(tab, size);
            tab.setTextSize(13); tab.setMinHeight(0); tab.setMinimumHeight(0);
        }
        LinearLayout panels = ui.column(); panels.addView(ingredients); panels.addView(steps); panels.addView(tips); ui.add(content, panels, 16);
        Runnable refresh = () -> {
            if (section == 1) buildSteps.run();
            ingredients.setVisibility(section == 0 ? VISIBLE : GONE); steps.setVisibility(section == 1 ? VISIBLE : GONE); tips.setVisibility(section == 2 ? VISIBLE : GONE);
            ui.select(foodTab, section == 0); ui.select(stepTab, section == 1); ui.select(tipsTab, section == 2);
        };
        foodTab.setOnClickListener(v -> { section = 0; refresh.run(); }); stepTab.setOnClickListener(v -> { section = 1; refresh.run(); }); tipsTab.setOnClickListener(v -> { section = 2; refresh.run(); });
        section = Math.max(0, Math.min(2, this.state.getInt("section"))); refresh.run();
        scroll = ui.scroll(content); addView(scroll, new LayoutParams(-1, 0, 1)); restoreScroll(scroll);
        LinearLayout footer = ui.row(); footer.setBackgroundColor(0xffffffff); footer.setPadding(ui.dp(16), ui.dp(12), ui.dp(16), ui.dp(12)); footer.setElevation(ui.dp(5));
        Button favorite = ui.button(data.library.isFavorite(id) ? R.string.recipe_favorited : R.string.recipe_favorite, () -> {}); favorite.setTextSize(13);
        favorite.setOnClickListener(v -> { boolean saved = data.library.toggleFavorite(id); saveLibrary(); favorite.setText(saved ? R.string.recipe_favorited : R.string.recipe_favorite); });
        footer.addView(favorite, new LayoutParams(0, ui.dp(48), 1));
        Button cook = ui.button(R.string.recipe_start_cook, () -> { section = 1; refresh.run(); scroll.post(() -> scroll.smoothScrollTo(0, tabs.getTop())); }); ui.select(cook, true);
        LayoutParams cookSize = new LayoutParams(0, ui.dp(48), 1.4f); cookSize.leftMargin = ui.dp(12); footer.addView(cook, cookSize); addView(footer);
    }
    private void statistic(LinearLayout parent, int label, String value) {
        LinearLayout item = ui.column(); item.setGravity(Gravity.CENTER);
        TextView title = ui.muted(getContext().getText(label), 12); title.setGravity(Gravity.CENTER); item.addView(title);
        TextView text = ui.text(value, 15, true); text.setGravity(Gravity.CENTER); ui.add(item, text, 10); parent.addView(item, new LayoutParams(0, -2, 1));
    }
    @Override public Bundle saveState() {
        Bundle saved = super.saveState(); if (scroll != null) saved.putInt("scroll", scroll.getScrollY()); saved.putInt("section", section);
        boolean[] checked = new boolean[ingredientChecks.size()]; for (int i = 0; i < checked.length; i++) checked[i] = ingredientChecks.get(i).isChecked();
        saved.putBooleanArray("ingredients_checked", checked); return saved;
    }
}
