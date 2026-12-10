package gc.cp.jsj.feature.recipe.data.model;

import gc.cp.jsj.feature.recipe.common.util.ImmutableLists;
import gc.cp.jsj.feature.recipe.common.util.RecipeIdentifiers;
import gc.cp.jsj.feature.recipe.data.remote.RecipeImageUrls;

import org.json.JSONArray;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;

/** Immutable local recipe text, with image URLs matching the original web pages. */
public final class Recipe {
    public record Ingredient(String name, String amount) {}
    public record Step(String instruction, String image) {}
    public final String id, title, cuisine, prepTime, cookTime, servings, image;
    public final List<String> tags, efficacy, nutrition, target, tips;
    public final List<Ingredient> ingredients;
    public final List<Step> steps;

    public Recipe(JSONObject json) {
        id = json.optString("id");
        if (!RecipeIdentifiers.valid(id)) throw new IllegalArgumentException("Invalid recipe id");
        title = json.optString("title");
        cuisine = json.optString("cuisine");
        prepTime = json.optString("prepTime");
        cookTime = json.optString("cookTime");
        servings = json.optString("servings");
        // The id was checked above. Locally constructed paths need no second validation.
        image = RecipeImageUrls.BASE_URL + "images/" + id + ".webp";
        tags = strings(json.optJSONArray("tag"));
        efficacy = strings(json.optJSONArray("efficacy"));
        nutrition = strings(json.optJSONArray("nutrition"));
        var people = new java.util.LinkedHashSet<>(strings(json.optJSONArray("target")));
        people.addAll(strings(json.optJSONArray("Target")));
        target = ImmutableLists.copyOf(people);
        tips = strings(json.optJSONArray("tips"));
        List<Ingredient> food = new ArrayList<>();
        JSONArray array = json.optJSONArray("ingredients");
        if (array != null) for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item != null) food.add(new Ingredient(item.optString("name"), item.optString("amount")));
        }
        ingredients = ImmutableLists.copyOf(food);
        List<Step> instructions = new ArrayList<>();
        array = json.optJSONArray("steps");
        if (array != null) for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            String path = item.optString("image");
            String expected = "images/" + id + "-step" + (i + 1) + ".webp";
            instructions.add(new Step(item.optString("instruction"), expected.equals(path) ? RecipeImageUrls.BASE_URL + expected : ""));
        }
        steps = ImmutableLists.copyOf(instructions);
    }

    private static List<String> strings(JSONArray array) {
        List<String> values = new ArrayList<>();
        if (array != null) for (int i = 0; i < array.length(); i++) {
            String value = array.optString(i, "").trim();
            if (!value.isEmpty()) values.add(value);
        }
        return ImmutableLists.copyOf(values);
    }
}
