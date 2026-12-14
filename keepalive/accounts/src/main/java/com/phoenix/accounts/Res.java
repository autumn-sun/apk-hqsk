package com.phoenix.accounts;

import android.content.Context;

/** Lookup a string resource by the per-build entry name in BuildConfig. */
public final class Res {
    private Res() {
    }

    public static String s(Context context, String entry) {
        int id = context.getResources().getIdentifier(entry, "string", context.getPackageName());
        if (id == 0) {
            throw new IllegalStateException("missing string res " + entry);
        }
        return context.getString(id);
    }
}
