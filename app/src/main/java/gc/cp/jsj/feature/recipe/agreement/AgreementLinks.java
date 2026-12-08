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

/** A fixed pair of remote documents; entry parameters can never supply arbitrary WebView URLs. */
public final class AgreementLinks {
    private static final String BASE_PATH = "/apk/agreement/hngc/";
    private static final String BASE = "https://static.yuyongcompany.com" + BASE_PATH;
    private AgreementLinks() {}
    public static String url(Context context, boolean privacy) {
        return privacy ? Uri.parse(BASE + "PrivacyAgreement.html").buildUpon()
                .appendQueryParameter("appName", context.getString(R.string.app_name)).build().toString() : BASE + "UserAgreement.html";
    }
    public static boolean allowed(Uri uri) {
        return "https".equalsIgnoreCase(uri.getScheme()) && "static.yuyongcompany.com".equalsIgnoreCase(uri.getHost())
                && uri.getUserInfo() == null && (uri.getPort() == -1 || uri.getPort() == 443)
                && ((BASE_PATH + "UserAgreement.html").equals(uri.getPath())
                    || (BASE_PATH + "PrivacyAgreement.html").equals(uri.getPath()));
    }
    public static void useInternalViewer(TextView text) {
        SpannableString message = new SpannableString(text.getText());
        for (URLSpan link : message.getSpans(0, message.length(), URLSpan.class)) {
            int start = message.getSpanStart(link), end = message.getSpanEnd(link);
            boolean privacy = link.getURL().contains("PrivacyAgreement.html"); message.removeSpan(link);
            message.setSpan(new ClickableSpan() {
                @Override public void onClick(View view) { view.getContext().startActivity(AgreementActivity.intent(view.getContext(), privacy)); }
            }, start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        }
        text.setText(message); text.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
    }
}
