package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.data.model.Recipe;
import java.util.*;
import java.util.function.Consumer;

/** Two cards per recycled ListView row. Each card owns its own click target. */
public final class RecipeGridAdapter extends BaseAdapter {
    private final RecipeUi ui;
    private final RecipeImageLoader images;
    private final Consumer<Recipe> click;
    private List<Recipe> recipes = Collections.emptyList();
    public RecipeGridAdapter(Context context, RecipeImageLoader images, Consumer<Recipe> click) {
        ui = new RecipeUi(context); this.images = images; this.click = click;
    }
    public void submit(List<Recipe> data) { recipes = new ArrayList<>(data); notifyDataSetChanged(); }
    @Override public int getCount() { return (recipes.size() + 1) / 2; }
    @Override public Recipe getItem(int position) { return recipes.get(position * 2); }
    @Override public long getItemId(int position) { return position; }
    @Override public boolean isEnabled(int position) { return false; }
    @Override public View getView(int position, View recycled, ViewGroup parent) {
        LinearLayout row;
        if (recycled instanceof LinearLayout) row = (LinearLayout) recycled;
        else {
            row = ui.row(); row.setGravity(Gravity.TOP);
            for (int i = 0; i < 2; i++) {
                View card = LayoutInflater.from(ui.context).inflate(R.layout.recipe_grid_card, row, false);
                LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, -2, 1);
                if (i == 0) size.rightMargin = ui.dp(6); else size.leftMargin = ui.dp(6);
                row.addView(card, size); card.setFocusable(true); card.setElevation(ui.dp(1));
            }
        }
        for (int i = 0; i < 2; i++) {
            View card = row.getChildAt(i); int index = position * 2 + i;
            card.setVisibility(index < recipes.size() ? View.VISIBLE : View.INVISIBLE);
            if (index >= recipes.size()) { card.setOnClickListener(null); continue; }
            Recipe recipe = recipes.get(index);
            ((TextView) card.findViewById(R.id.recipe_item_title)).setText(recipe.title);
            ((TextView) card.findViewById(R.id.recipe_item_description)).setText(recipe.cookTime + " · " + recipe.cuisine);
            images.bind(card.findViewById(R.id.recipe_item_image), recipe.image, 600);
            card.setContentDescription(recipe.title); card.setOnClickListener(v -> click.accept(recipe));
        }
        return row;
    }
}
