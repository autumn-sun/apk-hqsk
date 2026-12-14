package gc.cp.jsj.feature.recipe.common.widget;

import android.content.Context;
import android.os.Bundle;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.RecipeNavigator;

/** Small native page base. Business logic remains in each feature's own screen/repository. */
public abstract class RecipeScreen extends LinearLayout {
    protected final RecipeUi ui;
    protected final RecipeRepository data;
    protected final RecipeNavigator navigator;
    protected final RecipeImageLoader images;
    protected final Bundle state;
    public RecipeScreen(Context context, RecipeRepository data, RecipeNavigator navigator,
                        RecipeImageLoader images, Bundle state) {
        super(context); this.data = data; this.navigator = navigator; this.images = images;
        this.state = state == null ? new Bundle() : state; ui = new RecipeUi(context); setOrientation(VERTICAL);
    }
    protected void inflate(int layout) { android.view.LayoutInflater.from(getContext()).inflate(layout, this, true); }
    protected FrameLayout header(int title, boolean back) {
        FrameLayout toolbar = findViewById(R.id.recipe_toolbar); ui.bindToolbar(toolbar, title, back ? navigator::back : null); return toolbar;
    }
    protected void saveLibrary() { data.save(error -> ui.toast(R.string.recipe_save_error)); }
    protected void restoreScroll(ScrollView scroll) { scroll.post(() -> scroll.scrollTo(0, state.getInt("scroll"))); }
    public Bundle saveState() { return new Bundle(state); }
    /** Called when a cached page becomes visible again. Refresh data without rebuilding its views. */
    public void onShown() {}
    public void close() {}
    public boolean handleBack() { return false; }
}
