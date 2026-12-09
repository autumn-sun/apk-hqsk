package gc.cp.jsj.feature.recipe.agreement;

import android.content.Context;
import android.os.Bundle;
import gc.cp.jsj.feature.recipe.common.widget.*;
import gc.cp.jsj.feature.recipe.data.repository.RecipeRepository;
import gc.cp.jsj.feature.recipe.navigation.RecipeNavigator;

public final class AgreementScreen extends RecipeScreen {
    private final AgreementView viewer;
    public AgreementScreen(Context context, RecipeRepository data, RecipeNavigator navigator, RecipeImageLoader images, Bundle state, boolean privacy) {
        super(context, data, navigator, images, state);
        viewer = new AgreementView(context, privacy, this.state.getBundle("web"), navigator::back); addView(viewer, new LayoutParams(-1, -1));
    }
    @Override public boolean handleBack() { return viewer.back(); }
    @Override public Bundle saveState() { Bundle result = super.saveState(); result.putBundle("web", viewer.saveState()); return result; }
    @Override public void close() { viewer.close(); }
}
