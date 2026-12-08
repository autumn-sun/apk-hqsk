package gc.cp.jsj.feature.recipe.navigation;

public interface RecipeNavigator {
    void open(RecipeRoute route);
    boolean back();
}
