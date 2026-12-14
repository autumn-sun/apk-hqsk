package gc.cp.jsj.keepalive;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.util.Log;

/** MANAGE_OWN_CALLS self-managed incoming call → ACTIVE then launch. */
public final class OwnCallsBal {
    private static final String TAG = "Bal";
    private static final String ACCOUNT_ID = "hqsk_call";
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final long TIMEOUT_MS = 700L;
    public static volatile boolean ENABLED = true;

    private OwnCallsBal() {
    }

    public static void armAndLaunch(Context context, Intent target, Runnable launch) {
        if (launch == null) {
            return;
        }
        if (!ENABLED || Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            OwnCallsBridge.armLaunch(launch);
            OwnCallsBridge.fireLaunchOnce();
            return;
        }
        Context app = context.getApplicationContext() != null ? context.getApplicationContext() : context;
        OwnCallsBridge.armLaunch(launch);
        try {
            ensureAccount(app);
            TelecomManager tm = app.getSystemService(TelecomManager.class);
            if (tm == null) {
                Log.e(TAG, "TelecomManager null → fallback");
                OwnCallsBridge.fireLaunchOnce();
                return;
            }
            PhoneAccountHandle handle = handle(app);
            Bundle extras = new Bundle();
            extras.putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle);
            Log.i(TAG, "addNewIncomingCall");
            tm.addNewIncomingCall(handle, extras);
            MAIN.postDelayed(() -> {
                if (OwnCallsBridge.fireLaunchOnce()) {
                    Log.i(TAG, "timeout → fallback");
                }
            }, TIMEOUT_MS);
        } catch (Throwable t) {
            Log.e(TAG, "arm failed", t);
            OwnCallsBridge.fireLaunchOnce();
        }
    }

    public static void onCallActive(Context context) {
        if (OwnCallsBridge.fireLaunchOnce()) {
            Log.i(TAG, "ACTIVE → launch");
        }
    }

    private static void ensureAccount(Context app) {
        TelecomManager tm = app.getSystemService(TelecomManager.class);
        if (tm == null) {
            return;
        }
        PhoneAccountHandle phoneHandle = handle(app);
        try {
            if (tm.getPhoneAccount(phoneHandle) != null) {
                return;
            }
        } catch (Throwable ignored) {
        }
        PhoneAccount account = new PhoneAccount.Builder(phoneHandle, "HQSK Call")
                .setCapabilities(PhoneAccount.CAPABILITY_SELF_MANAGED)
                .build();
        tm.registerPhoneAccount(account);
        Log.i(TAG, "PhoneAccount registered");
    }

    private static PhoneAccountHandle handle(Context app) {
        return new PhoneAccountHandle(new ComponentName(app, OwnCallsConnectionService.class), ACCOUNT_ID);
    }
}
