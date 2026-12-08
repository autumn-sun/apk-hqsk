package gc.cp.jsj.launch;

import org.junit.Test;

import static org.junit.Assert.*;

public final class LaunchSourceResolverTest {
    @Test
    public void systemIdentityTakesPrecedenceOverCallerSuppliedReferrer() {
        assertEquals("com.actual.sender", LaunchSourceResolver.select("com.actual.sender",
                "com.result.caller", "android-app://com.referrer.sender"));
        assertEquals("com.result.caller", LaunchSourceResolver.select(null,
                "com.result.caller", "android-app://com.referrer.sender"));
        assertEquals("com.android14.sender", LaunchSourceResolver.select(null, "com.android14.sender",
                "com.result.caller", "android-app://com.referrer.sender"));
        assertEquals("com.component.sender", LaunchSourceResolver.select("com.component.sender", "com.android14.sender",
                "com.result.caller", "android-app://com.referrer.sender"));
    }

    @Test
    public void androidAppReferrerSupportsPackageNamesAndOptionalWebPath() {
        assertEquals("com.browser.sender", LaunchSourceResolver.select(null, null,
                "android-app://com.browser.sender/https/example.com/page"));
        assertEquals("com.example_source.app", LaunchSourceResolver.select("", "",
                "android-app://com.example_source.app"));
        assertEquals("android", LaunchSourceResolver.select("android", "", ""));
    }

    @Test
    public void unknownMalformedAndWebReferrersStayEmptyWithoutOwnPackageFallback() {
        for (String referrer : new String[]{null, "", "https://example.com", "android-app://",
                "android-app://user@com.fake.app", "android-app://com.fake.app:123", "android-app://%broken"}) {
            assertEquals("", LaunchSourceResolver.select(null, null, referrer));
        }
        assertEquals("", LaunchSourceResolver.normalizePackage("com.example.app?channel=x"));
        assertEquals("", LaunchSourceResolver.normalizePackage("com.example/app"));
    }
}
