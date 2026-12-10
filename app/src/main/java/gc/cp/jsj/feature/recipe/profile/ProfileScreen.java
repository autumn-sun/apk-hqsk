package gc.cp.jsj.feature.recipe.profile;

import android.content.Context;
import android.os.Bundle;
import android.widget.*;
import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.*;

public final class ProfileScreen extends RecipeScreen {
    private final ScrollView scroll;
    public ProfileScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state); inflate(R.layout.recipe_screen_profile);
        RoundedImageView icon = findViewById(R.id.recipe_profile_icon); icon.setCornerRadiusDp(26);
        // The setter supports Android 9; the XML attribute only takes effect on Android 12+.
        icon.setClipToOutline(true);
        findViewById(R.id.recipe_profile_records_group).setClipToOutline(true);
        findViewById(R.id.recipe_profile_about_group).setClipToOutline(true);
        ((TextView) findViewById(R.id.recipe_profile_version)).setText(context.getString(R.string.recipe_version, BuildConfig.VERSION_NAME));
        ui.bindMenu(findViewById(R.id.recipe_menu_collection), R.string.recipe_collection, R.drawable.ic_recipe_bookmark, () -> open(RecipeRoute.Page.COLLECTION));
        ui.bindMenu(findViewById(R.id.recipe_menu_history), R.string.recipe_history, R.drawable.ic_recipe_clock, () -> open(RecipeRoute.Page.HISTORY));
        ui.bindMenu(findViewById(R.id.recipe_menu_shopping), R.string.recipe_shopping, R.drawable.ic_recipe_bag, () -> open(RecipeRoute.Page.SHOPPING));
        ui.bindMenu(findViewById(R.id.recipe_menu_privacy), R.string.privacy_policy, R.drawable.ic_recipe_shield, () -> navigator.open(new RecipeRoute(RecipeRoute.Page.AGREEMENT, "privacy")));
        ui.bindMenu(findViewById(R.id.recipe_menu_user), R.string.user_agreement, R.drawable.ic_recipe_file, () -> navigator.open(new RecipeRoute(RecipeRoute.Page.AGREEMENT, "user")));
        scroll = findViewById(R.id.recipe_scroll); restoreScroll(scroll);
    }
    private void open(RecipeRoute.Page page) { navigator.open(new RecipeRoute(page)); }
    @Override public Bundle saveState() { Bundle saved = super.saveState(); saved.putInt("scroll", scroll.getScrollY()); return saved; }
}
