package gc.cp.jsj.feature.recipe.agreement;

import android.content.Context;
import android.os.Bundle;
import android.view.View;
import android.webkit.*;
import android.widget.*;
import gc.cp.jsj.R;
import gc.cp.jsj.feature.recipe.common.widget.RecipeUi;
import gc.cp.jsj.logging.AppLog;

/** The only WebView in the content feature. Recipes never pass through this class. */
public final class AgreementView extends LinearLayout {
    private final RecipeUi ui;
    private final boolean privacy;
    private final FrameLayout frame;
    private WebView web;
    private final LinearLayout error;
    private final ProgressBar loading;
    private boolean failed, closed;
    public AgreementView(Context context, boolean privacy, Bundle state, Runnable back) {
        super(context); this.privacy = privacy; ui = new RecipeUi(context); setOrientation(VERTICAL);
        setBackgroundColor(0xffffffff);
        addView(ui.toolbar(privacy ? R.string.privacy_policy : R.string.user_agreement, back));
        loading = new ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal); addView(loading, new LayoutParams(-1, ui.dp(3)));
        frame = new FrameLayout(context); addView(frame, new LayoutParams(-1, 0, 1));
        error = ui.column(); error.setGravity(android.view.Gravity.CENTER); ui.padded(error);
        error.setBackgroundColor(android.graphics.Color.WHITE); error.addView(ui.text(R.string.recipe_agreement_error, 16, false));
        error.addView(ui.button(R.string.reload, this::load));
        createWeb(); frame.addView(error, new FrameLayout.LayoutParams(-1, -1)); error.setVisibility(GONE);
        if (state == null || web.restoreState(state) == null || !AgreementLinks.allowed(android.net.Uri.parse(web.getUrl() == null ? "" : web.getUrl()))) load();
    }
    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    @SuppressWarnings("deprecation")
    private void createWeb() {
        web = new WebView(getContext());
        // The privacy document fills appName/companyName from its query string using JavaScript.
        web.getSettings().setJavaScriptEnabled(true); web.getSettings().setAllowFileAccess(false); web.getSettings().setAllowContentAccess(false);
        web.getSettings().setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onProgressChanged(WebView view, int progress) { loading.setProgress(progress); }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return !AgreementLinks.allowed(request.getUrl());
            }
            @Override public void onPageStarted(WebView view, String url, android.graphics.Bitmap icon) {
                failed = false; loading.setVisibility(VISIBLE); error.setVisibility(GONE);
            }
            @Override public void onPageFinished(WebView view, String url) { loading.setVisibility(GONE); if (!failed) error.setVisibility(GONE); }
            @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError failure) {
                if (request.isForMainFrame()) showError("code=" + failure.getErrorCode());
            }
            @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse response) {
                if (request.isForMainFrame()) showError("http=" + response.getStatusCode());
            }
            @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                frame.removeView(view); view.destroy(); web = null; showError("renderer gone"); return true;
            }
        }); frame.addView(web, 0, new FrameLayout.LayoutParams(-1, -1));
    }
    private void showError(String reason) {
        failed = true; error.setVisibility(VISIBLE); loading.setVisibility(GONE);
        AppLog.w(AppLog.Category.WEBVIEW, "agreement.load", reason);
    }
    private void load() {
        if (closed) return;
        if (web == null) createWeb(); failed = false; error.setVisibility(GONE); loading.setVisibility(VISIBLE);
        web.loadUrl(AgreementLinks.url(getContext(), privacy));
    }
    public boolean back() {
        if (web != null && web.canGoBack()) { web.goBack(); return true; } return false;
    }
    public Bundle saveState() { Bundle state = new Bundle(); if (web != null) web.saveState(state); return state; }
    public void close() {
        closed = true;
        if (web != null) { web.stopLoading(); frame.removeView(web); web.destroy(); web = null; }
    }
}
