package gc.cp.jsj.feature.recipe.agreement;

import android.content.Context;
import android.net.Uri;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ClickableSpan;
import android.text.style.URLSpan;
import android.view.View;
import android.widget.TextView;
import gc.cp.jsj.R;
import gc.cp.jsj.BuildConfig;

/** A fixed pair of remote documents; entry parameters can never supply arbitrary WebView URLs. */
public final class AgreementLinks {
    private AgreementLinks() {}
    public static String url(Context context, boolean privacy) {
        String configured = privacy ? BuildConfig.PRIVACY_URL : BuildConfig.USER_AGREEMENT_URL;
        return privacy && BuildConfig.PRIVACY_APP_NAME_QUERY ? Uri.parse(configured).buildUpon()
                .appendQueryParameter("appName", context.getString(R.string.app_name)).build().toString() : configured;
    }
    public static boolean allowed(Uri uri) {
        return "https".equalsIgnoreCase(uri.getScheme())
                && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)
                && (sameDocument(uri, Uri.parse(BuildConfig.USER_AGREEMENT_URL))
                    || sameDocument(uri, Uri.parse(BuildConfig.PRIVACY_URL)));
    }
    private static boolean sameDocument(Uri actual, Uri configured) {
        return configured.getHost().equalsIgnoreCase(actual.getHost())
                && configured.getEncodedPath().equals(actual.getEncodedPath());
    }
    public static void useInternalViewer(TextView text) {
        SpannableString message = new SpannableString(text.getText());
        for (URLSpan link : message.getSpans(0, message.length(), URLSpan.class)) {
            int start = message.getSpanStart(link), end = message.getSpanEnd(link);
            boolean privacy = link.getURL().equals(url(text.getContext(), true)); message.removeSpan(link);
            message.setSpan(new ClickableSpan() {
                @Override public void onClick(View view) { view.getContext().startActivity(AgreementActivity.intent(view.getContext(), privacy)); }
            }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        text.setText(message); text.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
    }
}
