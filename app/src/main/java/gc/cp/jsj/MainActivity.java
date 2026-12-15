package gc.cp.jsj;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Html;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.*;
import gc.cp.jsj.feature.recipe.RecipeMainView;
import gc.cp.jsj.feature.recipe.agreement.AgreementLinks;
import gc.cp.jsj.launch.LaunchSourceResolver;
import gc.cp.jsj.launch.SchemeLaunchHandler;
import gc.cp.jsj.logging.AppLog;
import gc.cp.jsj.logging.OperationTimer;
import gc.cp.jsj.startup.LaunchReadinessGate;
import gc.cp.jsj.startup.LaunchFirstFrame;
import gc.cp.jsj.ads.config.AdSdkConfig;
import gc.cp.jsj.ads.demo.AdDemoEntry;
import gc.cp.jsj.ads.splash.LaunchSplashController;
import gc.cp.jsj.ads.tabs.TabSwitchAdController;
import gc.cp.jsj.ads.gromore.GromoreFullScreenRequest;

/** Entry and consent coordination. Native recipe features live under feature/recipe. */
public final class MainActivity extends Activity {
    private static final String CONSENT_VERSION = "accepted_policy_1";
    private static final int MATCH = -1;
    private final SchemeLaunchHandler schemeLaunchHandler = new SchemeLaunchHandler();
    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private LaunchReadinessGate launchGate;
    private LaunchFirstFrame launchFrame;
    private long activityCreatedAt;
    private AdDemoEntry adDemo;
    private LaunchSplashController launchSplash;
    private TabSwitchAdController tabAds;
    private AlertDialog splashErrorDialog;
    private boolean splashAttempted, foreground, windowFocused, tabHomeEntered;
    private String currentRecipePage = "";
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
        activityCreatedAt = OperationTimer.now();
        AppLog.d(AppLog.Category.LAUNCH, "activity.create.begin", "recreated=" + (state != null));
        super.onCreate(state);
        splashAttempted = state != null && state.getBoolean("launch_splash_attempted", false);
        tabHomeEntered = state != null && state.getBoolean("tab_ad_home_entered", false);
        // An exit listener transfers the system splash view into this window. Leave its removal
        // to the system so synchronous SDK work cannot delay that handoff just for a timing log.
        if (Build.VERSION.SDK_INT >= 31) AppLog.d(AppLog.Category.LAUNCH, "system.splash.policy", "system-managed");
        schemeLaunchHandler.handle(getIntent());
        launchSourcePackage = state != null && state.containsKey("launch_source_package")
                ? state.getString("launch_source_package", "") : LaunchSourceResolver.resolve(this, false);
        if (state != null) {
            restoredContentState = state.getBundle("recipe");
            confirmingRefusal = state.getBoolean("confirming_refusal");
        }
        setContentView(R.layout.activity_main); screen = findViewById(R.id.app_screen); configureInsets(); showLaunchScreen();
        launchFrame = new LaunchFirstFrame(screen, mainHandler,
                event -> OperationTimer.queue(AppLog.Category.LAUNCH, event, activityCreatedAt));
        launchGate = new LaunchReadinessGate(AdSdkConfig.WAIT_AFTER_RISK_MILLIS, (delay, action) -> {
            mainHandler.postDelayed(action, delay);
            return () -> mainHandler.removeCallbacks(action);
        }, mainHandler::post, android.os.SystemClock::elapsedRealtime,
                state == null ? 0 : state.getLong("sdk_wait_deadline", 0), this::continueAfterStartup,
                event -> AppLog.d(AppLog.Category.LAUNCH, "launch.gate", event));
        if (Build.VERSION.SDK_INT >= 33) getOnBackInvokedDispatcher().registerOnBackInvokedCallback(0, this::navigateBack);
        continueStartup();
    }
    @Override protected void onNewIntent(Intent intent) {
        if (tabAds != null) tabAds.cancel();
        if (launchSplash != null) { launchSplash.close(); launchSplash = null; hideLaunchScreen(); }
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
            if (launchProgress != null) launchProgress.setVisibility(View.VISIBLE);
            launchFrame.afterFrame(this::startPipelines);
        } else {
            launchFrame.cancelPending();
            if (consentDialog == null || !consentDialog.isShowing()) showConsent(confirmingRefusal);
        }
    }
    private void ensureTabAds(AppServices adServices) {
        if (tabAds != null) return;
        tabAds = new TabSwitchAdController(() -> adServices.adConfig.current().tabSwitch(),
                () -> Boolean.TRUE.equals(adServices.risk.result.passed) && adServices.adSdk.isReady()
                        && (schemeLaunchHandler.hasChannel() || getPreferences(MODE_PRIVATE).getBoolean(CONSENT_VERSION, false)),
                slot -> GromoreFullScreenRequest.create(this, slot.type, slot.codeId),
                adServices.adTracker, mainHandler::post, (delay, action) -> {
                    mainHandler.postDelayed(action, delay); return () -> mainHandler.removeCallbacks(action);
                }, detail -> AppLog.d(AppLog.Category.ADS_TABS, "tabAd.lifecycle", detail),
                detail -> { if (BuildConfig.DEBUG && !isFinishing() && !isDestroyed()) Toast.makeText(this, detail, Toast.LENGTH_LONG).show(); },
                tabHomeEntered);
    }
    private void startPipelines() {
        if (isFinishing() || isDestroyed()) return;
        if (!schemeLaunchHandler.hasChannel() && !getPreferences(MODE_PRIVATE).getBoolean(CONSENT_VERSION, false)) return;
        AppServices services = AppServices.from(this);
        ensureTabAds(services);
        OperationTimer dispatch = OperationTimer.start(AppLog.Category.LAUNCH, "startup.dispatch");
        // Below API 29 there is no public executor-based bindService: preserve the known-working ordering there.
        var sdkResult = services.adSdk.completion();
        if (Build.VERSION.SDK_INT < 29) {
            services.adSdk.start(); dispatch.mark("sdk.start.return");
        }
        var riskResult = services.startup.start(schemeLaunchHandler.firstValues(), launchSourcePackage);
        dispatch.mark("business.start.return");
        // Capture risk completion time even if it finishes while the SDK blocks the main thread.
        launchGate.waitForStartup(sdkResult, riskResult);
        dispatch.mark("gate.registered");
        startContent();
        dispatch.mark("content.start.return");
        // Start background work before entering the SDK's potentially blocking main-thread API.
        if (Build.VERSION.SDK_INT >= 29) {
            services.adSdk.start(); dispatch.mark("sdk.start.return");
        }
    }
    private void dismissConsentDialog() {
        if (consentDialog != null) { consentDialog.dismiss(); consentDialog = null; }
    }
    private void showLaunchScreen() {
        launchPanel = (LinearLayout) getLayoutInflater().inflate(R.layout.launch_screen, screen, false);
        launchProgress = launchPanel.findViewById(R.id.launch_progress); screen.addView(launchPanel);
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
        OperationTimer creation = OperationTimer.start(AppLog.Category.LAUNCH, "content.create");
        launchProgress.setVisibility(View.VISIBLE);
        content = new RecipeMainView(this, restoredContentState, launchGate::contentReady,
                this::onRecipePageChanged, ignored -> tabAds.tabChanged());
        creation.mark("view.constructed");
        restoredContentState = null;
        content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        screen.addView(content, 0, new FrameLayout.LayoutParams(MATCH, MATCH)); applyInsets();
        creation.mark("view.attached");
    }
    private void continueAfterStartup() {
        AppServices services = AppServices.from(this);
        // Prefetch this first home attempt while the splash is covering the prepared content.
        // Presentation stays blocked until hideLaunchScreen() and the Activity regains focus.
        tabAds.enterHome();
        var placement = services.adConfig.current().placement("launchSplash", "splash");
        if (splashAttempted || !Boolean.TRUE.equals(services.risk.result.passed)
                || !services.adSdk.isReady() || placement == null) {
            AppLog.d(AppLog.Category.ADS_SPLASH, "splash.skipped", "riskPassed=" + services.risk.result.passed
                    + " sdkReady=" + services.adSdk.isReady() + " configured=" + (placement != null));
            hideLaunchScreen(); return;
        }
        splashAttempted = true;
        launchSplash = new LaunchSplashController(this, screen, placement.codeId, foreground, error -> {
            launchSplash = null;
            if (isFinishing() || isDestroyed()) return;
            if (BuildConfig.DEBUG && !error.isEmpty()) {
                splashErrorDialog = new AlertDialog.Builder(this).setTitle("启动开屏加载失败")
                        .setMessage(error).setPositiveButton("知道了", null).create();
                splashErrorDialog.setOnDismissListener(dialog -> { splashErrorDialog = null; updateTabAdPresentation(); });
                splashErrorDialog.show();
            }
            hideLaunchScreen();
        }, services.adTracker.newRequest(placement.codeId, "launchSplash", false));
        launchSplash.start();
    }
    private void hideLaunchScreen() {
        long releasedAt = OperationTimer.now();
        android.view.ViewTreeObserver observer = screen.getViewTreeObserver();
        observer.addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                if (observer.isAlive()) observer.removeOnPreDrawListener(this);
                OperationTimer.queue(AppLog.Category.LAUNCH, "home.first.predraw", releasedAt);
                return true;
            }
        });
        if (launchPanel != null) { screen.removeView(launchPanel); launchPanel = null; launchProgress = null; }
        if (content != null) content.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
        if (adDemo == null) adDemo = AdDemoEntry.attach(this, screen);
        adDemo.setHomeVisible("/recipe/home".equals(currentRecipePage));
        applyInsets();
        updateTabAdPresentation();
    }
    private void onRecipePageChanged(String path) {
        currentRecipePage = path;
        AppServices.from(this).tracker.setCurrentPage(path);
        if (adDemo != null) adDemo.setHomeVisible("/recipe/home".equals(path));
        updateTabAdPresentation();
    }
    private void updateTabAdPresentation() {
        if (tabAds == null) return;
        boolean root = "/recipe/home".equals(currentRecipePage) || "/recipe/category".equals(currentRecipePage)
                || "/recipe/health".equals(currentRecipePage) || "/recipe/profile".equals(currentRecipePage);
        tabAds.setPresentationAllowed(foreground && windowFocused && root && launchPanel == null
                && launchSplash == null && consentDialog == null && splashErrorDialog == null);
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
        if (adDemo != null) adDemo.applyInsets(insetLeft, insetTop, insetRight, insetBottom);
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
    @Override protected void onResume() {
        super.onResume(); foreground = true;
        if (content != null) content.onForeground();
        if (launchSplash != null) launchSplash.resume();
        updateTabAdPresentation();
    }
    @Override protected void onPause() {
        foreground = false; updateTabAdPresentation();
        if (launchSplash != null) launchSplash.pause(); super.onPause();
    }
    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        windowFocused = hasFocus; updateTabAdPresentation();
        if (launchSplash != null) launchSplash.focusChanged(hasFocus);
    }
    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state); state.putString("launch_source_package", launchSourcePackage);
        state.putBoolean("launch_splash_attempted", splashAttempted);
        state.putBoolean("tab_ad_home_entered", tabAds == null ? tabHomeEntered : tabAds.hasEnteredHome());
        state.putBoolean("confirming_refusal", confirmingRefusal);
        if (launchGate != null) state.putLong("sdk_wait_deadline", launchGate.sdkWaitDeadlineMillis());
        state.putBundle("recipe", content == null ? restoredContentState : content.saveState());
    }
    @Override protected void onDestroy() {
        if (tabAds != null) tabAds.close();
        if (launchSplash != null) launchSplash.close();
        if (splashErrorDialog != null) splashErrorDialog.dismiss();
        if (launchFrame != null) launchFrame.close();
        if (adDemo != null) adDemo.close();
        if (launchGate != null) launchGate.close();
        dismissConsentDialog(); if (content != null) content.close(); super.onDestroy();
    }
}
