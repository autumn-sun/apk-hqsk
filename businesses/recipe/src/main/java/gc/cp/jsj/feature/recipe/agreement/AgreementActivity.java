package gc.cp.jsj.feature.recipe.agreement;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.WindowInsets;

/** Allows reading the agreements from the consent dialog before any recipe content is initialized. */
public final class AgreementActivity extends Activity {
    private AgreementView viewer;
    public static Intent intent(Context context, boolean privacy) { return new Intent(context, AgreementActivity.class).putExtra("privacy", privacy); }
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        viewer = new AgreementView(this, getIntent().getBooleanExtra("privacy", false), state == null ? null : state.getBundle("web"), this::goBack);
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        viewer.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
                view.setPadding(safe.left, safe.top, safe.right, safe.bottom);
            } else view.setPadding(insets.getSystemWindowInsetLeft(), insets.getSystemWindowInsetTop(), insets.getSystemWindowInsetRight(), insets.getSystemWindowInsetBottom());
            return insets;
        }); setContentView(viewer);
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::goBack);
    }
    private void goBack() { if (!viewer.back()) finish(); }
    @Override @android.annotation.SuppressLint("GestureBackNavigation") @SuppressWarnings("deprecation") public void onBackPressed() { goBack(); }
    @Override protected void onSaveInstanceState(Bundle state) { super.onSaveInstanceState(state); state.putBundle("web", viewer.saveState()); }
    @Override protected void onDestroy() { if (viewer != null) viewer.close(); super.onDestroy(); }
}
