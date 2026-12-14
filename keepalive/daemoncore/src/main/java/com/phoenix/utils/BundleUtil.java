package com.phoenix.utils;

import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;

import androidx.core.app.BundleCompat;

public class BundleUtil {
    private static final String TAG = "EXTRA_KEY_BUNDLE";

    public static IBinder getBinder(Intent intent0, String key) {
        Bundle bundle0 = intent0.getBundleExtra(TAG);
        IBinder binder = bundle0 == null ? null : BundleCompat.getBinder(bundle0, key);
        return binder;
    }

    public static Bundle putBinder(Intent intent0, String key, IBinder iBinder0) {
        Bundle bundle0 = new Bundle();
        BundleCompat.putBinder(bundle0, key, iBinder0);
        intent0.putExtra(TAG, bundle0);
        return bundle0;
    }
}


