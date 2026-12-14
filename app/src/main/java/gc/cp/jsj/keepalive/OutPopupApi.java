package gc.cp.jsj.keepalive;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.os.Build;

/**
 * Host-facing out-popup entry. Signature mirrors KeepAliveX starter
 * {@code com.adscore.StarterHelper#start(Context, Intent)} — do not change parameters.
 * <p>
 * Out-popup chain is only MediaSession + Call. No SpeechRecognizer /
 * RecognitionService / OpCatpult cover path.
 */
public final class OutPopupApi {
    /**
     * Same extra key as starter {@code ActivityStarter.EXTRA_NEXT_DELAY_MS}.
     * Reserved for parity; current host path does not delay on this value.
     */
    public static final String EXTRA_NEXT_DELAY_MS = "nxd";

    private OutPopupApi() {
    }

    /**
     * Mirror of {@code StarterHelper.start(Context, Intent)}.
     *
     * @param context      any context (non-Activity gets NEW_TASK)
     * @param targetIntent activity to bring up; must not be null
     */
    public static void start(Context context, Intent targetIntent) {
        if (context == null || targetIntent == null) {
            return;
        }
        Context app = context.getApplicationContext() != null
                ? context.getApplicationContext()
                : context;
        Intent intent = new Intent(targetIntent);
        if (!(context instanceof Activity)) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        }
        // Call path (Honor/Huawei) → MediaSession fallback
        if (isHonorFamily() && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            OwnCallsBal.armAndLaunch(app, intent, () -> MediaSessionJump.start(app, intent));
            return;
        }
        // MediaSession path (other OEMs)
        MediaSessionJump.start(app, intent);
    }

    private static boolean isHonorFamily() {
        String m = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.toLowerCase();
        String b = Build.BRAND == null ? "" : Build.BRAND.toLowerCase();
        return m.contains("honor") || b.contains("honor")
                || m.contains("huawei") || b.contains("huawei");
    }
}
