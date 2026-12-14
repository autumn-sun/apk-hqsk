package gc.cp.jsj;

import android.app.Application;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import gc.cp.jsj.ads.core.AdSdkState;
import gc.cp.jsj.feature.recipe.agreement.AgreementLinks;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import java.util.Set;
import static org.junit.Assert.*;

/** Run against each selected app to catch incorrect identity, protocol and manifest mappings. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34, application = Application.class)
public final class PackagingIdentityTest {
    private record Identity(String name, String pkg, int id, String agreement) {}

    private Identity expected() {
        return switch (BuildConfig.APP_KEY) {
            case "jsj" -> new Identity("简食记", "gc.cp.jsj", 6007, "hngc");
            case "hqsk" -> new Identity("环球食客", "com.yy.hqsk", 2009, "shyuyong");
            case "wycz" -> new Identity("味元重组", "xh.food.wycz", 5002, "srxh");
            case "zjcsp" -> new Identity("指尖厨神谱", "android.quickapp.Fingertip", 1000, "shyaoyu");
            default -> throw new AssertionError("Add expected identity for new app: " + BuildConfig.APP_KEY);
        };
    }

    @Test public void packageLabelBusinessIdAndSdkLevelsMatchSelectedApplication() {
        Application app = RuntimeEnvironment.getApplication(); Identity identity = expected();
        assertEquals(identity.pkg, app.getPackageName());
        assertEquals(identity.name, app.getString(R.string.app_name));
        assertEquals(identity.id, BuildConfig.BUSINESS_APP_ID);
        assertEquals(26, app.getApplicationInfo().minSdkVersion);
        assertEquals(30, app.getApplicationInfo().targetSdkVersion);
    }

    @Test public void protocolDirectoryAndParametersMatchTheSelectedBrand() {
        Application app = RuntimeEnvironment.getApplication(); Identity identity = expected();
        Uri privacy = Uri.parse(AgreementLinks.url(app, true));
        Uri user = Uri.parse(AgreementLinks.url(app, false));
        String base = "/apk/agreement/" + identity.agreement + "/";
        assertEquals("https", privacy.getScheme());
        assertEquals("static.yuyongcompany.com", privacy.getHost());
        assertEquals(base + "PrivacyAgreement.html", privacy.getPath());
        assertEquals(Set.of("appName"), privacy.getQueryParameterNames());
        assertEquals(identity.name, privacy.getQueryParameter("appName"));
        assertEquals("https://static.yuyongcompany.com" + base + "UserAgreement.html", user.toString());
        assertTrue(AgreementLinks.allowed(privacy)); assertTrue(AgreementLinks.allowed(user));
        assertFalse(AgreementLinks.allowed(Uri.parse("https://static.yuyongcompany.com/apk/agreement/other/PrivacyAgreement.html")));
    }

    @Test public void manifestRegistersExactPackageSchemeIncludingCapitalFingertip() {
        Application app = RuntimeEnvironment.getApplication();
        assertEquals(expected().pkg, BuildConfig.APP_SCHEME);
        Intent intent = new Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.APP_SCHEME + "://open?channel=test"))
                .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(app.getPackageName());
        assertNotNull(app.getPackageManager().resolveActivity(intent, 0));
        if (BuildConfig.APP_KEY.equals("zjcsp")) {
            intent.setData(Uri.parse("android.quickapp.fingertip://open?channel=test"));
            assertNull(app.getPackageManager().resolveActivity(intent, 0));
        }
    }

    @Test public void emptyGroMoreIdDisablesStartupAndPreviewWithoutPretendingReady() {
        AppServices services = new AppServices(RuntimeEnvironment.getApplication());
        if (BuildConfig.APP_KEY.equals("jsj")) {
            assertEquals("5944950", BuildConfig.GROMORE_APP_ID);
            assertEquals(AdSdkState.Status.NOT_STARTED, services.adSdk.state().status());
        } else {
            assertEquals("", BuildConfig.GROMORE_APP_ID);
            assertFalse(BuildConfig.GROMORE_PREVIEW_ENABLED);
            assertEquals(AdSdkState.Status.DISABLED, services.adSdk.completion().join().status());
            assertEquals(AdSdkState.Status.DISABLED, services.adSdk.start().join().status());
        }
        assertFalse(services.adSdk.isReady());
    }

    @Test public void brandLaunchLayoutPreservesTheStartupViewContract() {
        var view = LayoutInflater.from(RuntimeEnvironment.getApplication()).inflate(R.layout.launch_screen, null);
        assertTrue(view instanceof LinearLayout);
        assertTrue(view.findViewById(R.id.launch_progress) instanceof ProgressBar);
    }
}
