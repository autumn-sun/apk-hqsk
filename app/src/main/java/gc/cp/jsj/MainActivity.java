package gc.cp.jsj;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.text.Html;
import android.text.method.LinkMovementMethod;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import gc.cp.jsj.launch.SchemeLaunchHandler;
import gc.cp.jsj.launch.LaunchSourceResolver;
import gc.cp.jsj.logging.AppLog;

public final class MainActivity extends Activity {
    private static final String HOST = "static.yuyongcompany.com";
    private static final String BASE_PATH = "/app/recipe/app-common-v10001/";
    private static final String BASE_URL = "https://" + HOST + BASE_PATH;
    private static final String AGREEMENT_URL = "https://" + HOST + "/app/public/html/hngc/";
    private static final int PAPER = 0xfffafafa;
    private static final String CONSENT_VERSION = "accepted_policy_1";
    private static final int WHITE = 0xffffffff;
    private static final int INK = 0xff202e29;
    private static final int MUTED = 0xff596762;
    private static final int GREEN = 0xff2c614d;
    private static final int ACTIVE_TAB = 0xff408a52;
    private static final int BORDER = 0xffe4e8e0;
    private static final int MATCH = -1;
    private static final int WRAP = -2;

    private enum Tab {
        HOME(R.string.home, R.drawable.ic_home, "index.html"),
        CATEGORIES(R.string.categories, R.drawable.ic_categories, "category.html"),
        HEALTH(R.string.health, R.drawable.ic_health, "health.html"),
        PROFILE(R.string.profile, R.drawable.ic_profile, "mine.html");

        final int title;
        final int icon;
        final String path;

        Tab(int title, int icon, String path) {
            this.title = title;
            this.icon = icon;
            this.path = path;
        }
    }

    private final LinearLayout[] tabButtons = new LinearLayout[Tab.values().length];
    private FrameLayout screen;
    private LinearLayout mainLayout;
    private LinearLayout launchPanel;
    private ProgressBar launchProgress;
    private final Runnable launchTimeout = this::hideLaunchScreen;
    private int insetLeft, insetTop, insetRight, insetBottom;
    private boolean confirmingRefusal;
    private FrameLayout webFrame;
    private LinearLayout errorPanel;
    private TextView errorDetail;
    private WebView webView;
    private Tab selectedTab = Tab.HOME;
    private String currentUrl;
    private String compatibilityScript;
    private boolean clearHistoryOnFinish;
    private boolean pageFailed;
    private Bundle restoredWebState;
    private AlertDialog consentDialog;
    private String launchSourcePackage = "";
    private final SchemeLaunchHandler schemeLaunchHandler = new SchemeLaunchHandler();

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        schemeLaunchHandler.handle(getIntent());
        launchSourcePackage = state != null && state.containsKey("launch_source_package")
                ? state.getString("launch_source_package", "") : LaunchSourceResolver.resolve(this, false);
        if (state != null) {
            restoredWebState = state.getBundle("web");
            selectedTab = Tab.valueOf(state.getString("tab", Tab.HOME.name()));
            currentUrl = state.getString("page");
            confirmingRefusal = state.getBoolean("confirming_refusal");
        }
        screen = new FrameLayout(this);
        configureInsets(screen);
        setContentView(screen);
        showLaunchScreen();

        if (Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);
        }
        continueStartup();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        launchSourcePackage = LaunchSourceResolver.resolve(this, true);
        schemeLaunchHandler.handle(intent);
        continueStartup();
    }

    private void continueStartup() {
        boolean hasChannel = schemeLaunchHandler.hasChannel();
        boolean accepted = getPreferences(MODE_PRIVATE).getBoolean(CONSENT_VERSION, false);
        AppLog.d(AppLog.Category.CONSENT, "startup.gate", "hasChannel=" + hasChannel
                + " savedConsent=" + accepted + " action=" + getIntent().getAction()
                + " sourcePackage=" + launchSourcePackage
                + " decision=" + (hasChannel || accepted ? "continue" : "show-consent"));
        if (hasChannel || accepted) {
            dismissConsentDialog();
            confirmingRefusal = false;
            AppServices.from(this).startup.start(schemeLaunchHandler.firstValues(), launchSourcePackage);
            startContent(restoredWebState);
            restoredWebState = null;
        } else if (consentDialog == null || !consentDialog.isShowing()) {
            showConsent(confirmingRefusal);
        }
    }

    private void dismissConsentDialog() {
        if (consentDialog != null) {
            consentDialog.dismiss();
            consentDialog = null;
        }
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
        String userLink = "<a href=\"" + AGREEMENT_URL + "UserAgreement.html\">"
                + getString(R.string.user_agreement) + "</a>";
        String privacyLink = "<a href=\"" + Uri.parse(AGREEMENT_URL + "PrivacyAgreement.html").buildUpon()
                .appendQueryParameter("appName", getString(R.string.app_name)).toString()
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
            text.setMovementMethod(LinkMovementMethod.getInstance());
        }
    }

    private void startContent(Bundle webState) {
        if (mainLayout != null) {
            return;
        }
        launchProgress.setVisibility(View.VISIBLE);
        compatibilityScript = readCompatibilityScript();
        createLayout();
        createWebView();
        if (webState == null || webView.restoreState(webState) == null) {
            if (currentUrl != null && isAllowed(Uri.parse(currentUrl))) {
                open(currentUrl, true);
            } else {
                openTab(selectedTab);
            }
        }
        screen.postDelayed(launchTimeout, 10000);
    }

    private void hideLaunchScreen() {
        if (launchPanel != null) {
            screen.removeCallbacks(launchTimeout);
            screen.removeView(launchPanel);
            launchPanel = null;
            launchProgress = null;
            mainLayout.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
            applyInsets();
        }
    }

    private void createLayout() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(PAPER);
        webFrame = new FrameLayout(this);
        webFrame.setBackgroundColor(WHITE);
        root.addView(webFrame, new LinearLayout.LayoutParams(MATCH, 0, 1));
        createWebOverlays();
        addDivider(root);

        LinearLayout navigation = new LinearLayout(this);
        navigation.setBackgroundColor(PAPER);
        root.addView(navigation, new LinearLayout.LayoutParams(MATCH, WRAP));
        for (Tab tab : Tab.values()) {
            LinearLayout button = new LinearLayout(this);
            button.setOrientation(LinearLayout.VERTICAL);
            button.setGravity(Gravity.CENTER);
            button.setContentDescription(getString(tab.title));
            button.setFocusable(true);
            button.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
            button.setOnClickListener(view -> openTab(tab));
            LinearLayout.LayoutParams size = new LinearLayout.LayoutParams(0, dp(52), 1);
            navigation.addView(button, size);

            ImageView icon = new ImageView(this);
            icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            icon.setImageResource(tab.icon);
            button.addView(icon, new LinearLayout.LayoutParams(dp(21), dp(21)));
            TextView caption = label(tab.title, 12, MUTED, false);
            caption.setGravity(Gravity.CENTER);
            caption.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            button.addView(caption);
            tabButtons[tab.ordinal()] = button;
        }
        updateTabButtons();
        mainLayout = root;
        mainLayout.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        screen.addView(mainLayout, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
        applyInsets();
    }

    @SuppressWarnings("deprecation")
    private void configureInsets(View root) {
        if (Build.VERSION.SDK_INT >= 30) {
            getWindow().setDecorFitsSystemWindows(false);
        }
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        root.setOnApplyWindowInsetsListener((view, insets) -> {
            if (Build.VERSION.SDK_INT >= 30) {
                var safe = insets.getInsets(WindowInsets.Type.systemBars()
                        | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime());
                insetLeft = safe.left;
                insetTop = safe.top;
                insetRight = safe.right;
                insetBottom = safe.bottom;
            } else {
                insetLeft = insets.getSystemWindowInsetLeft();
                insetTop = insets.getSystemWindowInsetTop();
                insetRight = insets.getSystemWindowInsetRight();
                insetBottom = insets.getSystemWindowInsetBottom();
            }
            applyInsets();
            return Build.VERSION.SDK_INT >= 30 ? WindowInsets.CONSUMED : insets.consumeSystemWindowInsets();
        });
        applyInsets();
    }

    @SuppressWarnings("deprecation")
    private void applyInsets() {
        boolean homeUnderStatusBar = currentUrl != null
                && (BASE_PATH + Tab.HOME.path).equals(Uri.parse(currentUrl).getPath());
        if (mainLayout != null) {
            mainLayout.setPadding(insetLeft, homeUnderStatusBar ? 0 : insetTop, insetRight, insetBottom);
        }
        if (launchPanel != null) {
            launchPanel.setPadding(insetLeft, 0, insetRight, insetBottom);
        }
        boolean lightStatusIcons = launchPanel != null || (homeUnderStatusBar && !pageFailed);
        if (Build.VERSION.SDK_INT >= 30) {
            WindowInsetsController controller = screen.getWindowInsetsController();
            if (controller != null) {
                int mask = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                        | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
                controller.setSystemBarsAppearance(lightStatusIcons
                        ? WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS : mask, mask);
            }
        } else {
            int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            getWindow().getDecorView().setSystemUiVisibility(lightStatusIcons
                    ? flags : flags | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        }
    }

    private void createWebOverlays() {
        errorPanel = new LinearLayout(this);
        errorPanel.setOrientation(LinearLayout.VERTICAL);
        errorPanel.setGravity(Gravity.CENTER);
        errorPanel.setPadding(dp(28), dp(20), dp(28), dp(20));
        errorPanel.setBackgroundColor(WHITE);
        TextView errorTitle = label(R.string.page_unavailable, 23, INK, true);
        errorTitle.setGravity(Gravity.CENTER);
        errorPanel.addView(errorTitle);
        errorDetail = label(R.string.connection_tip, 15, MUTED, false);
        errorDetail.setPadding(0, dp(8), 0, dp(12));
        errorDetail.setGravity(Gravity.CENTER);
        errorPanel.addView(errorDetail);
        Button reload = new Button(this);
        reload.setText(R.string.reload);
        reload.setOnClickListener(view -> retry());
        errorPanel.addView(reload, new LinearLayout.LayoutParams(WRAP, WRAP));
        errorPanel.setVisibility(View.GONE);
        webFrame.addView(errorPanel, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void createWebView() {
        if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
            WebView.setWebContentsDebuggingEnabled(true);
        }
        webView = new WebView(this);
        webView.setId(View.generateViewId());
        webView.setBackgroundColor(WHITE);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        webView.setWebViewClient(new PageClient());
        webFrame.addView(webView, 0, new FrameLayout.LayoutParams(MATCH, MATCH));
    }

    private void updateTabButtons() {
        for (Tab tab : Tab.values()) {
            LinearLayout button = tabButtons[tab.ordinal()];
            boolean selected = tab == selectedTab;
            button.setSelected(selected);
            button.setBackground(buttonBackground(PAPER));
            ImageView icon = (ImageView) button.getChildAt(0);
            icon.setColorFilter(selected ? ACTIVE_TAB : INK);
            TextView caption = (TextView) button.getChildAt(1);
            caption.setTextColor(selected ? ACTIVE_TAB : MUTED);
            caption.setTypeface(Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL);
        }
    }

    private void openTab(Tab tab) {
        selectedTab = tab;
        updateTabButtons();
        String url = BASE_URL + tab.path;
        open(tab == Tab.PROFILE ? withAppInfo(url) : url, true);
    }

    private String withAppInfo(String url) {
        return Uri.parse(url).buildUpon()
                .appendQueryParameter("appName", getString(R.string.app_name))
                .appendQueryParameter("appId", Integer.toString(BuildConfig.BUSINESS_APP_ID)).toString();
    }

    private void open(String url, boolean clearHistory) {
        if (webView == null) {
            createWebView();
        }
        currentUrl = url;
        clearHistoryOnFinish = clearHistory;
        showLoading();
        webView.loadUrl(url);
    }

    private void retry() {
        if (currentUrl == null) {
            openTab(selectedTab);
        } else {
            open(currentUrl, clearHistoryOnFinish);
        }
    }

    private void showLoading() {
        pageFailed = false;
        errorPanel.setVisibility(View.GONE);
        applyInsets();
    }

    private void showError(CharSequence detail) {
        pageFailed = true;
        hideLaunchScreen();
        applyInsets();
        errorDetail.setText(detail);
        errorPanel.setVisibility(View.VISIBLE);
    }

    private static boolean isAllowed(Uri uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && HOST.equalsIgnoreCase(uri.getHost())
                && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443);
    }

    private final class PageClient extends WebViewClient {
        @Override
        public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            if (!request.isForMainFrame() || isAllowed(request.getUrl())) {
                return false;
            }
            if (request.hasGesture() && "https".equalsIgnoreCase(request.getUrl().getScheme())) {
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, request.getUrl()));
                } catch (ActivityNotFoundException exception) {
                    Toast.makeText(MainActivity.this, R.string.browser_unavailable, Toast.LENGTH_SHORT).show();
                }
            }
            return true;
        }

        @Override
        public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
            if (isAllowed(Uri.parse(url))) {
                currentUrl = url;
                showLoading();
            }
        }

        @Override
        public void onPageFinished(WebView view, String url) {
            if (!url.equals(view.getUrl()) || !isAllowed(Uri.parse(url))) {
                return;
            }
            if (clearHistoryOnFinish) {
                view.clearHistory();
                clearHistoryOnFinish = false;
            }
            hideLaunchScreen();
            String path = Uri.parse(url).getPath();
            AppServices.from(MainActivity.this).tracker.setCurrentPage(path);
            if (!pageFailed && path != null && path.startsWith(BASE_PATH)) {
                view.evaluateJavascript(compatibilityScript, null);
            }
        }

        @Override
        public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame()) {
                if ((getApplicationInfo().flags & ApplicationInfo.FLAG_DEBUGGABLE) != 0) {
                    AppLog.d(AppLog.Category.WEBVIEW, "page.load.error", "url=" + request.getUrl()
                            + " code=" + error.getErrorCode() + " description=" + error.getDescription());
                }
                showError(getText(R.string.connection_tip));
            }
        }

        @Override
        public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
            if (request.isForMainFrame()) {
                showError(getString(R.string.http_error, response.getStatusCode()));
            }
        }

        @Override
        public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            webFrame.removeView(view);
            view.destroy();
            if (view == webView) {
                webView = null;
                showError(getText(R.string.connection_tip));
            }
            return true;
        }
    }

    private String readCompatibilityScript() {
        try (InputStream stream = getAssets().open("route-compat.js")) {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                bytes.write(buffer, 0, count);
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not load page navigation script", exception);
        }
    }

    private void navigateBack() {
        if (mainLayout == null) {
            return;
        }
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
        } else if (selectedTab != Tab.HOME) {
            openTab(Tab.HOME);
        } else {
            finish();
        }
    }

    // Android 12 and lower use this fallback; newer devices register a back callback.
    @SuppressLint("GestureBackNavigation")
    @SuppressWarnings("deprecation")
    @Override
    public void onBackPressed() {
        navigateBack();
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putString("launch_source_package", launchSourcePackage);
        state.putBoolean("confirming_refusal", confirmingRefusal);
        state.putString("tab", selectedTab.name());
        state.putString("page", currentUrl);
        if (webView != null) {
            Bundle webState = new Bundle();
            webView.saveState(webState);
            state.putBundle("web", webState);
        } else if (restoredWebState != null) {
            state.putBundle("web", restoredWebState);
        }
    }

    @Override
    protected void onDestroy() {
        dismissConsentDialog();
        screen.removeCallbacks(launchTimeout);
        if (webView != null) {
            webFrame.removeView(webView);
            webView.destroy();
            webView = null;
        }
        super.onDestroy();
    }

    private TextView label(int text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        }
        return view;
    }

    private void addDivider(LinearLayout container) {
        View line = new View(this);
        line.setBackgroundColor(BORDER);
        container.addView(line, new LinearLayout.LayoutParams(MATCH, dp(1)));
    }

    private RippleDrawable buttonBackground(int color) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(dp(15));
        return new RippleDrawable(ColorStateList.valueOf(0x262c614d), drawable, null);
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
