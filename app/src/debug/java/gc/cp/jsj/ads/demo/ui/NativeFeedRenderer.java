package gc.cp.jsj.ads.demo.ui;

import android.app.Activity;
import android.graphics.Color;
import android.text.util.Linkify;
import android.view.View;
import android.view.ViewGroup;
import android.widget.*;
import com.bytedance.sdk.openadsdk.*;
import java.util.*;
import java.util.function.Consumer;

/** Minimal native feed card, preserving SDK media, logo, click registration and compliance info. */
public final class NativeFeedRenderer {
    private final Activity activity;
    private final DemoImageLoader images;
    public NativeFeedRenderer(Activity activity, DemoImageLoader images) { this.activity = activity; this.images = images; }
    public View build(TTFeedAd ad, TTNativeAd.AdInteractionListener interaction, Consumer<String> imageFailure) {
        LinearLayout card = new LinearLayout(activity); card.setOrientation(LinearLayout.VERTICAL);
        card.setPadding(dp(16), dp(12), dp(16), dp(12)); card.setBackgroundColor(Color.WHITE);
        List<View> click = new ArrayList<>();
        LinearLayout heading = new LinearLayout(activity); heading.setGravity(android.view.Gravity.CENTER_VERTICAL);
        ImageView icon = new ImageView(activity); icon.setScaleType(ImageView.ScaleType.CENTER_CROP);
        heading.addView(icon, new LinearLayout.LayoutParams(dp(42), dp(42))); click.add(icon);
        if (ad.getIcon() != null) images.load(icon, ad.getIcon().getImageUrl(), error -> imageFailure.accept("图标素材：" + error));
        TextView title = text(ad.getTitle(), 17); heading.addView(title, new LinearLayout.LayoutParams(0, -2, 1)); click.add(title);
        heading.addView(text("广告", 11));
        if (ad.getAdLogo() != null) {
            ImageView logo = new ImageView(activity); logo.setImageBitmap(ad.getAdLogo()); logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            heading.addView(logo, new LinearLayout.LayoutParams(dp(36), dp(24)));
        }
        card.addView(heading);
        TextView description = text(ad.getDescription(), 14); card.addView(description); click.add(description);
        View media = ad.getAdView();
        if (media != null) {
            if (media.getParent() instanceof ViewGroup parent) parent.removeView(media);
            FrameLayout video = new FrameLayout(activity); video.addView(media, new FrameLayout.LayoutParams(-1, -1));
            card.addView(video, new LinearLayout.LayoutParams(-1, dp(220))); click.add(video);
        } else if (ad.getImageList() != null && !ad.getImageList().isEmpty()) {
            LinearLayout artwork = new LinearLayout(activity);
            int count = Math.min(3, ad.getImageList().size());
            for (int i = 0; i < count; i++) {
                ImageView image = new ImageView(activity); image.setScaleType(ImageView.ScaleType.FIT_CENTER);
                artwork.addView(image, new LinearLayout.LayoutParams(0, dp(count == 1 ? 220 : 120), 1)); click.add(image);
                images.load(image, ad.getImageList().get(i).getImageUrl(), imageFailure);
            }
            card.addView(artwork);
        }
        TextView source = text(ad.getSource(), 12); card.addView(source); click.add(source);
        ComplianceInfo compliance = ad.getComplianceInfo();
        if (compliance != null) {
            TextView info = text("应用：" + compliance.getAppName() + "  版本：" + compliance.getAppVersion()
                    + "\n开发者：" + compliance.getDeveloperName() + "\n隐私：" + compliance.getPrivacyUrl()
                    + "\n权限：" + compliance.getPermissionUrl() + "\n功能：" + compliance.getFunctionDescUrl()
                    + "\n权限内容：" + compliance.getPermissionsMap(), 11);
            Linkify.addLinks(info, Linkify.WEB_URLS); info.setMovementMethod(android.text.method.LinkMovementMethod.getInstance());
            card.addView(info);
        }
        Button action = new Button(activity);
        String button = ad.getButtonText(); action.setText(button == null || button.isBlank() ? "查看详情" : button);
        card.addView(action, new LinearLayout.LayoutParams(-1, dp(48)));
        ad.setActivityForDownloadApp(activity);
        // Same six-argument registration used by the supplied official native-feed example.
        ad.registerViewForInteraction(card, null, click, List.of(action), null, interaction);
        ScrollView scroll = new ScrollView(activity); scroll.addView(card); return scroll;
    }
    private int dp(int value) { return Math.round(value * activity.getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size) {
        TextView view = new TextView(activity); view.setText(value); view.setTextSize(size); view.setTextColor(0xff202e29);
        view.setPadding(dp(4), dp(6), dp(4), dp(6)); return view;
    }
}
