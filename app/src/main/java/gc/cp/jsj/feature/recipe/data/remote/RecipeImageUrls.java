package gc.cp.jsj.feature.recipe.data.remote;

import gc.cp.jsj.feature.recipe.common.util.RecipeIdentifiers;

/** Image paths used by the original recipe web pages, independent of API environments. */
public final class RecipeImageUrls {
    public static final String BASE_URL = "https://static.yuyongcompany.com/app/recipe/app-common-v10001/";

    private RecipeImageUrls() {}

    public static String resolve(String path) {
        if (path == null || !path.startsWith("images/") || !path.endsWith(".webp")
                || !RecipeIdentifiers.valid(path, 7, path.length() - 5)) return "";
        return BASE_URL + path;
    }

    public static boolean allowed(String url) {
        return url != null && url.startsWith(BASE_URL)
                && !resolve(url.substring(BASE_URL.length())).isEmpty();
    }
}
