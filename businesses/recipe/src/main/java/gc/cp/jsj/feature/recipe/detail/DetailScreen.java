package gc.cp.jsj.feature.recipe.detail;

import android.content.Context;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.model.Recipe;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.*;
import java.util.ArrayList;

/** XML defines the page and row shapes; recipe data only binds text, images and actions. */
public final class DetailScreen extends RecipeScreen {
    private ScrollView scroll;
    private final ArrayList<CheckBox> ingredientChecks = new ArrayList<>();
    private int section;
    public DetailScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state, String id) {
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_detail); header(R.string.recipe_detail_title, true);
        Recipe recipe = data.catalog.find(id);
        if (recipe == null) { ((TextView) findViewById(R.id.recipe_detail_title)).setText(R.string.recipe_no_results); return; }
        data.library.visit(id); saveLibrary(); scroll = findViewById(R.id.recipe_scroll);
        ImageView cover = findViewById(R.id.recipe_detail_cover); cover.setContentDescription(recipe.title); images.bind(cover, recipe.image, 1024);
        ((TextView) findViewById(R.id.recipe_detail_cuisine)).setText(recipe.cuisine);
        ((TextView) findViewById(R.id.recipe_detail_title)).setText(recipe.title);
        ((TextView) findViewById(R.id.recipe_detail_prep)).setText(recipe.prepTime);
        ((TextView) findViewById(R.id.recipe_detail_cook)).setText(recipe.cookTime);
        ((TextView) findViewById(R.id.recipe_detail_servings)).setText(recipe.servings);
        LinearLayout ingredients = findViewById(R.id.recipe_detail_ingredients), steps = findViewById(R.id.recipe_detail_steps), tips = findViewById(R.id.recipe_detail_tips_rows);
        LayoutInflater inflater = LayoutInflater.from(context); boolean[] checked = this.state.getBooleanArray("ingredients_checked");
        for (int i = 0; i < recipe.ingredients.size(); i++) {
            Recipe.Ingredient item = recipe.ingredients.get(i);
            CheckBox box = (CheckBox) inflater.inflate(R.layout.recipe_item_ingredient, ingredients, false);
            box.setText(context.getString(R.string.recipe_ingredient_description, item.name(), item.amount()));
            box.setChecked(checked != null && i < checked.length && checked[i]); ingredientChecks.add(box); ingredients.addView(box);
        }
        findViewById(R.id.recipe_detail_add).setOnClickListener(v -> {
            for (Recipe.Ingredient item : recipe.ingredients) data.library.addShopping(item.name() + " " + item.amount(), "其他");
            saveLibrary(); ui.toast(R.string.recipe_ingredients_added);
        });
        Runnable buildSteps = () -> {
            if (steps.getChildCount() != 0) return;
            for (int i = 0; i < recipe.steps.size(); i++) {
                Recipe.Step item = recipe.steps.get(i); View card = inflater.inflate(R.layout.recipe_item_step, steps, false);
                String number = context.getString(R.string.recipe_step_number, i + 1);
                ((TextView) card.findViewById(R.id.recipe_step_number)).setText(number);
                ((TextView) card.findViewById(R.id.recipe_step_instruction)).setText(item.instruction());
                ImageView photo = card.findViewById(R.id.recipe_step_image);
                if (item.image().isEmpty()) photo.setVisibility(GONE);
                else { photo.setContentDescription(number); images.bindWhenVisible(photo, item.image(), 1024); }
                steps.addView(card);
            }
        };
        for (String tip : recipe.tips) {
            TextView text = (TextView) inflater.inflate(R.layout.recipe_item_tip, tips, false); text.setText("• " + tip); tips.addView(text);
        }
        Button foodTab = findViewById(R.id.recipe_detail_food_tab), stepTab = findViewById(R.id.recipe_detail_steps_tab), tipsTab = findViewById(R.id.recipe_detail_tips_tab);
        Runnable refresh = () -> {
            if (section == 1) buildSteps.run();
            findViewById(R.id.recipe_detail_food).setVisibility(section == 0 ? VISIBLE : GONE);
            steps.setVisibility(section == 1 ? VISIBLE : GONE); findViewById(R.id.recipe_detail_tips).setVisibility(section == 2 ? VISIBLE : GONE);
            ui.select(foodTab, section == 0); ui.select(stepTab, section == 1); ui.select(tipsTab, section == 2);
        };
        foodTab.setOnClickListener(v -> { section = 0; refresh.run(); }); stepTab.setOnClickListener(v -> { section = 1; refresh.run(); }); tipsTab.setOnClickListener(v -> { section = 2; refresh.run(); });
        section = Math.max(0, Math.min(2, this.state.getInt("section"))); refresh.run(); restoreScroll(scroll);
        Button favorite = findViewById(R.id.recipe_detail_favorite);
        favorite.setText(data.library.isFavorite(id) ? R.string.recipe_favorited : R.string.recipe_favorite);
        favorite.setOnClickListener(v -> { boolean saved = data.library.toggleFavorite(id); saveLibrary(); favorite.setText(saved ? R.string.recipe_favorited : R.string.recipe_favorite); });
        findViewById(R.id.recipe_detail_cook_button).setSelected(true);
        findViewById(R.id.recipe_detail_cook_button).setOnClickListener(v -> {
            section = 1; refresh.run(); scroll.post(() -> scroll.smoothScrollTo(0, findViewById(R.id.recipe_detail_tabs).getTop()));
        });
    }
    @Override public Bundle saveState() {
        Bundle saved = super.saveState(); if (scroll != null) saved.putInt("scroll", scroll.getScrollY()); saved.putInt("section", section);
        boolean[] checked = new boolean[ingredientChecks.size()]; for (int i = 0; i < checked.length; i++) checked[i] = ingredientChecks.get(i).isChecked();
        saved.putBooleanArray("ingredients_checked", checked); return saved;
    }
}
