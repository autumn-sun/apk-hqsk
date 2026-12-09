package gc.cp.jsj.feature.recipe.profile;

import android.content.Context;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import gc.cp.jsj.BuildConfig;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.*;

public final class ProfileScreen extends RecipeScreen {
    private final ScrollView scroll;
    public ProfileScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state) {
        super(context, data, navigator, images, state);
        LinearLayout content = ui.column(), brand = ui.column(); brand.setGravity(Gravity.CENTER);
        brand.setBackground(ui.gradient()); brand.setPadding(ui.dp(20), ui.dp(30), ui.dp(20), ui.dp(32));
        RoundedImageView icon = new RoundedImageView(context);
        // The artwork has larger corners than recipe photos; crop out its white corner pixels.
        icon.setCornerRadiusDp(26); icon.setImageResource(R.drawable.ic_app);
        android.graphics.drawable.GradientDrawable iconOutline = new android.graphics.drawable.GradientDrawable();
        iconOutline.setColor(0xffff9944); iconOutline.setCornerRadius(ui.dp(26));
        icon.setBackground(iconOutline); icon.setClipToOutline(true); icon.setElevation(ui.dp(10));
        icon.setOutlineAmbientShadowColor(0x663c2314); icon.setOutlineSpotShadowColor(0x993c2314);
        icon.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        brand.addView(icon, new LayoutParams(ui.dp(74), ui.dp(74)));
        TextView name = ui.text(R.string.app_name, 25, true); name.setTextColor(0xffffffff); name.setGravity(Gravity.CENTER); ui.add(brand, name, 14);
        TextView version = ui.text(context.getString(R.string.recipe_version, BuildConfig.VERSION_NAME), 13, false);
        version.setTextColor(0xf2ffffff); version.setGravity(Gravity.CENTER); ui.add(brand, version, 8); content.addView(brand);
        LinearLayout body = ui.column(); body.setPadding(ui.dp(16), ui.dp(24), ui.dp(16), ui.dp(32));
        body.addView(ui.muted(context.getText(R.string.recipe_profile_records), 13));
        LinearLayout records = group();
        records.addView(ui.menu(R.string.recipe_collection, R.drawable.ic_recipe_bookmark, () -> open(RecipeRoute.Page.COLLECTION))); divider(records);
        records.addView(ui.menu(R.string.recipe_history, R.drawable.ic_recipe_clock, () -> open(RecipeRoute.Page.HISTORY))); divider(records);
        records.addView(ui.menu(R.string.recipe_shopping, R.drawable.ic_recipe_bag, () -> open(RecipeRoute.Page.SHOPPING))); ui.add(body, records, 12);
        ui.add(body, ui.muted(context.getText(R.string.recipe_profile_about), 13), 26);
        LinearLayout about = group();
        about.addView(ui.menu(R.string.privacy_policy, R.drawable.ic_recipe_shield, () -> navigator.open(new RecipeRoute(RecipeRoute.Page.AGREEMENT, "privacy")))); divider(about);
        about.addView(ui.menu(R.string.user_agreement, R.drawable.ic_recipe_file, () -> navigator.open(new RecipeRoute(RecipeRoute.Page.AGREEMENT, "user")))); ui.add(body, about, 12);
        content.addView(body); scroll = ui.scroll(content); addView(scroll, new LayoutParams(-1, -1)); restoreScroll(scroll);
    }
    private LinearLayout group() { LinearLayout group = ui.column(); group.setBackgroundResource(R.drawable.recipe_card); group.setClipToOutline(true); return group; }
    private void divider(LinearLayout parent) {
        View line = new View(getContext()); line.setBackgroundColor(ui.color(R.color.recipe_border));
        LayoutParams size = new LayoutParams(-1, ui.dp(1)); size.leftMargin = ui.dp(64); size.rightMargin = ui.dp(16); parent.addView(line, size);
    }
    private void open(RecipeRoute.Page page) { navigator.open(new RecipeRoute(page)); }
    @Override public Bundle saveState() { Bundle saved = super.saveState(); saved.putInt("scroll", scroll.getScrollY()); return saved; }
}
