package gc.cp.jsj.feature.recipe.navigation;

import android.os.Bundle;

public record RecipeRoute(Page page, String argument) {
    public enum Page { HOME, CATEGORY, HEALTH, PROFILE, SEARCH, DETAIL, COLLECTION, HISTORY, SHOPPING, AGREEMENT }
    public RecipeRoute(Page page) { this(page, ""); }
    public Bundle save() { Bundle state = new Bundle(); state.putString("page", page.name()); state.putString("argument", argument); return state; }
    public static RecipeRoute restore(Bundle state) {
        try { return new RecipeRoute(Page.valueOf(state.getString("page", "HOME")), state.getString("argument", "")); }
        catch (IllegalArgumentException error) { return new RecipeRoute(Page.HOME); }
    }
}
