package gc.cp.jsj.feature.recipe.common.util;

/** The existing ASCII recipe-id allowlist, without compiling a regex for every recipe/image. */
public final class RecipeIdentifiers {
    private RecipeIdentifiers() {}
    public static boolean valid(String value) { return value != null && valid(value, 0, value.length()); }
    public static boolean valid(String value, int start, int end) {
        if (value == null || start < 0 || end > value.length() || start >= end) return false;
        for (int i = start; i < end; i++) {
            char c = value.charAt(i);
            if (!((c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z') || (c >= '0' && c <= '9') || c == '_' || c == '-')) return false;
        }
        return true;
    }
}
