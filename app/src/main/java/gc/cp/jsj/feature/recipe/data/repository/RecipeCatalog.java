package gc.cp.jsj.feature.recipe.data.repository;

import gc.cp.jsj.feature.recipe.common.util.ImmutableLists;

import gc.cp.jsj.feature.recipe.data.model.Recipe;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.*;

/** Pure catalog operations shared by home, categories, search and saved lists. */
public final class RecipeCatalog {
    public enum Category { TAG, EFFICACY, NUTRITION, TARGET }
    private final List<Recipe> recipes;
    private final Map<String, Recipe> byId = new LinkedHashMap<>();

    public RecipeCatalog(String json) throws JSONException {
        this(new JSONObject(json));
    }

    public RecipeCatalog(JSONObject json) throws JSONException {
        var data = json.getJSONArray("recipes");
        for (int i = 0; i < data.length(); i++) {
            Recipe recipe = new Recipe(data.getJSONObject(i));
            if (byId.put(recipe.id, recipe) != null) throw new IllegalArgumentException("Duplicate recipe " + recipe.id);
        }
        if (byId.isEmpty()) throw new IllegalArgumentException("Empty recipe catalog");
        recipes = ImmutableLists.copyOf(byId.values());
    }

    public List<Recipe> all() { return recipes; }
    public Recipe find(String id) { return byId.get(id); }
    public List<Recipe> byIds(Collection<String> ids) {
        List<Recipe> result = new ArrayList<>();
        for (String id : ids) { Recipe recipe = find(id); if (recipe != null) result.add(recipe); }
        return result;
    }
    public List<String> categories(Category category) {
        Set<String> result = new LinkedHashSet<>();
        for (Recipe recipe : recipes) result.addAll(values(recipe, category));
        return ImmutableLists.copyOf(result);
    }
    public List<Recipe> filter(Category category, String value) {
        if (value == null || value.isEmpty()) return recipes;
        List<Recipe> result = new ArrayList<>();
        for (Recipe recipe : recipes) if (values(recipe, category).contains(value)) result.add(recipe);
        return result;
    }
    public List<Recipe> search(String keyword) {
        String query = keyword == null ? "" : keyword.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty()) return recipes;
        List<Recipe> result = new ArrayList<>();
        for (Recipe recipe : recipes) {
            StringBuilder text = new StringBuilder(recipe.title).append(' ').append(recipe.cuisine);
            for (Category category : Category.values()) text.append(' ').append(String.join(" ", values(recipe, category)));
            for (Recipe.Ingredient ingredient : recipe.ingredients) text.append(' ').append(ingredient.name());
            if (text.toString().toLowerCase(Locale.ROOT).contains(query)) result.add(recipe);
        }
        return result;
    }
    private List<String> values(Recipe recipe, Category category) {
        return switch (category) {
            case TAG -> recipe.tags; case EFFICACY -> recipe.efficacy;
            case NUTRITION -> recipe.nutrition; case TARGET -> recipe.target;
        };
    }
}
