package gc.cp.jsj.feature.recipe.data.remote;

/** Image paths used by the original recipe web pages, independent of API environments. */
public final class RecipeImageUrls {
    public static final String BASE_URL = "https://static.yuyongcompany.com/app/recipe/app-common-v10001/";

    private RecipeImageUrls() {}

    public static String resolve(String path) {
        if (path == null || !path.matches("images/[a-zA-Z0-9_-]+\\.webp")) return "";
        return BASE_URL + path;
    }

    public static boolean allowed(String url) {
        return url != null && url.startsWith(BASE_URL)
                && !resolve(url.substring(BASE_URL.length())).isEmpty();
    }
}
