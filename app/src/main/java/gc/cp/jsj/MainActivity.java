package gc.cp.jsj;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.os.Build;
import android.os.Bundle;
import android.text.Html;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.*;
import gc.cp.jsj.feature.recipe.RecipeMainView;
import gc.cp.jsj.feature.recipe.agreement.AgreementLinks;
import gc.cp.jsj.launch.LaunchSourceResolver;
import gc.cp.jsj.launch.SchemeLaunchHandler;
import gc.cp.jsj.logging.AppLog;

/** Entry and consent coordination. Native recipe features live under feature/recipe. */
public final class MainActivity extends Activity {
    private static final String CONSENT_VERSION = "accepted_policy_1";
    private static final int MATCH = -1, WRAP = -2, INK = 0xff202e29, GREEN = 0xff2c614d;
    private final SchemeLaunchHandler schemeLaunchHandler = new SchemeLaunchHandler();
    private FrameLayout screen;
    private LinearLayout launchPanel;
    private ProgressBar launchProgress;
    private RecipeMainView content;
    private Bundle restoredContentState;
    private AlertDialog consentDialog;
    private boolean confirmingRefusal;
    private String launchSourcePackage = "";
    private int insetLeft, insetTop, insetRight, insetBottom;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        schemeLaunchHandler.handle(getIntent());
        launchSourcePackage = state != null && state.containsKey("launch_source_package")
                ? state.getString("launch_source_package", "") : LaunchSourceResolver.resolve(this, false);
        if (state != null) {
            restoredContentState = state.getBundle("recipe");
            confirmingRefusal = state.getBoolean("confirming_refusal");
        }
        screen = new FrameLayout(this); configureInsets(); setContentView(screen); showLaunchScreen();
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::navigateBack);
        continueStartup();
    }
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent); setIntent(intent);
        launchSourcePackage = LaunchSourceResolver.resolve(this, true);
        schemeLaunchHandler.handle(intent); continueStartup();
    }
    private void continueStartup() {
        boolean hasChannel = schemeLaunchHandler.hasChannel();
        boolean accepted = getPreferences(MODE_PRIVATE).getBoolean(CONSENT_VERSION, false);
        AppLog.d(AppLog.Category.CONSENT, "startup.gate", "hasChannel=" + hasChannel
                + " savedConsent=" + accepted + " action=" + getIntent().getAction()
                + " sourcePackage=" + launchSourcePackage
                + " decision=" + (hasChannel || accepted ? "continue" : "show-consent"));
        if (hasChannel || accepted) {
            dismissConsentDialog(); confirmingRefusal = false;
            AppServices.from(this).startup.start(schemeLaunchHandler.firstValues(), launchSourcePackage);
            startContent();
        } else if (consentDialog == null || !consentDialog.isShowing()) showConsent(confirmingRefusal);
    }
    private void dismissConsentDialog() {
        if (consentDialog != null) { consentDialog.dismiss(); consentDialog = null; }
    }
    private void showLaunchScreen() {
        launchPanel = new LinearLayout(this);
        launchPanel.setOrientation(LinearLayout.VERTICAL);
        launchPanel.setBackgroundColor(Color.WHITE);
        launchPanel.setClickable(true);

        ImageView photo = new ImageView(this);
        photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
        photo.setImageResource(R.drawable.launch_kitchen);
        photo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        launchPanel.addView(photo, new LinearLayout.LayoutParams(MATCH, 0, 6));

        LinearLayout brand = new LinearLayout(this);
        brand.setOrientation(LinearLayout.VERTICAL);
        brand.setGravity(Gravity.CENTER);
        ImageView mark = new ImageView(this);
        mark.setImageResource(R.drawable.ic_app);
        brand.addView(mark, new LinearLayout.LayoutParams(dp(52), dp(52)));
        TextView name = label(R.string.app_name, 22, INK, true);
        LinearLayout.LayoutParams titleSize = new LinearLayout.LayoutParams(WRAP, WRAP);
        titleSize.topMargin = dp(10);
        brand.addView(name, titleSize);
        launchProgress = new ProgressBar(this);
        launchProgress.setIndeterminateTintList(ColorStateList.valueOf(GREEN));
        launchProgress.setContentDescription(getString(R.string.loading));
        launchProgress.setVisibility(View.INVISIBLE);
        LinearLayout.LayoutParams indicatorSize = new LinearLayout.LayoutParams(dp(24), dp(24));
        indicatorSize.topMargin = dp(16);
        brand.addView(launchProgress, indicatorSize);
        launchPanel.addView(brand, new LinearLayout.LayoutParams(MATCH, 0, 4));
        screen.addView(launchPanel, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void showConsent(boolean second) {
        dismissConsentDialog();
        confirmingRefusal = second;
        String userLink = "<a href=\"" + AgreementLinks.url(this, false) + "\">"
                + getString(R.string.user_agreement) + "</a>";
        String privacyLink = "<a href=\"" + AgreementLinks.url(this, true)
                .replace("&", "&amp;") + "\">" + getString(R.string.privacy_policy) + "</a>";
        CharSequence message = Html.fromHtml(getString(
                second ? R.string.consent_second_message : R.string.consent_first_message,
                userLink, privacyLink), Html.FROM_HTML_MODE_LEGACY);
        AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle(second ? R.string.consent_second_title : R.string.consent_first_title)
                .setMessage(message)
                .setCancelable(false)
                .setNegativeButton(second ? R.string.consent_exit : R.string.consent_decline, (ignored, button) -> {
                    if (second) {
                        finish();
                    } else {
                        showConsent(true);
                    }
                })
                .setPositiveButton(second ? R.string.consent_continue : R.string.consent_accept, (ignored, button) -> {
                    getPreferences(MODE_PRIVATE).edit().putBoolean(CONSENT_VERSION, true).apply();
                    continueStartup();
                })
                .show();
        consentDialog = dialog;
        TextView text = dialog.findViewById(android.R.id.message);
        if (text != null) {
            AgreementLinks.useInternalViewer(text);
        }
    }


    private void startContent() {
        if (content != null) return;
        launchProgress.setVisibility(View.VISIBLE);
        content = new RecipeMainView(this, restoredContentState, this::hideLaunchScreen,
                AppServices.from(this).tracker::setCurrentPage);
        restoredContentState = null;
        content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        screen.addView(content, 0, new FrameLayout.LayoutParams(MATCH, MATCH)); applyInsets();
    }
    private void hideLaunchScreen() {
        if (launchPanel != null) { screen.removeView(launchPanel); launchPanel = null; launchProgress = null; }
        if (content != null) content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        applyInsets();
    }
    @SuppressWarnings("deprecation") private void configureInsets() {
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        getWindow().setStatusBarColor(Color.TRANSPARENT); getWindow().setNavigationBarColor(Color.TRANSPARENT);
        screen.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                insetLeft = safe.left; insetTop = safe.top; insetRight = safe.right; insetBottom = safe.bottom;
            } else {
                insetLeft = insets.getSystemWindowInsetLeft(); insetTop = insets.getSystemWindowInsetTop();
                insetRight = insets.getSystemWindowInsetRight(); insetBottom = insets.getSystemWindowInsetBottom();
            }
            applyInsets(); return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets();
        });
    }
    @SuppressWarnings("deprecation") private void applyInsets() {
        if (content != null) content.setPadding(insetLeft, insetTop, insetRight, insetBottom);
        if (launchPanel != null) launchPanel.setPadding(insetLeft, 0, insetRight, insetBottom);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = screen.getWindowInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(launchPanel != null ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : mask, mask);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(launchPanel != null ? flags : flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }
    private void navigateBack() { if (content != null && !content.back()) finish(); }
    @Override @SuppressLint("GestureBackNavigation") @SuppressWarnings("deprecation")
    public void onBackPressed() { navigateBack(); }
    @Override protected void onResume() { super.onResume(); if (content != null) content.onForeground(); }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putString("launch_source_package", launchSourcePackage);
        state.putBoolean("confirming_refusal", confirmingRefusal);
        state.putBundle("recipe", content == null ? restoredContentState : content.saveState());
    }
    @Override protected void onDestroy() { dismissConsentDialog(); if (content != null) content.close(); super.onDestroy(); }
    private TextView label(int text, int size, int color, boolean bold) {
        TextView view = new TextView(this); view.setText(text); view.setTextSize(size); view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return view;
    }
    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }
}
