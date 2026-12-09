package gc.cp.jsj.feature.recipe.common.widget;

import gc.cp.jsj.feature.recipe.common.util.ImmutableLists;

import android.content.Context;
import android.view.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.data.model.Recipe;
import java.util.List;

public final class RecipeListAdapter extends BaseAdapter {
    private List<Recipe> recipes = java.util.Collections.emptyList();
    private final Context context;
    private final RecipeImageLoader images;
    public RecipeListAdapter(Context context, RecipeImageLoader images) { this.context = context; this.images = images; }
    public void submit(List<Recipe> value) { recipes = ImmutableLists.copyOf(value); notifyDataSetChanged(); }
    @Override public int getCount() { return recipes.size(); }
    @Override public Recipe getItem(int position) { return recipes.get(position); }
    @Override public long getItemId(int position) { return position; }
    @Override public View getView(int position, View recycled, ViewGroup parent) {
        View view = recycled != null ? recycled : LayoutInflater.from(context).inflate(R.layout.recipe_list_item, parent, false);
        Recipe recipe = getItem(position);
        ((TextView) view.findViewById(R.id.recipe_item_title)).setText(recipe.title);
        ((TextView) view.findViewById(R.id.recipe_item_description)).setText(context.getString(R.string.recipe_list_description, recipe.cuisine, recipe.cookTime, recipe.servings));
        images.bind(view.findViewById(R.id.recipe_item_image), recipe.image); return view;
    }
}
