package com.phoenix.hook;

import android.os.Handler;

import com.phoenix.utils.L;

public class HandlerDelegate {
    private static ReflectClass sClass;

    public static ReflectObjectField<Handler.Callback> mCallback;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    public static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.os.Handler");

        try {
            mCallback = (ReflectObjectField<Handler.Callback>) sClass.getDeclaredField(
                    "mCallback");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }
    }

    public static Class getOrigClass() {
        if (sClass == null) {
            sClass = null;
        }
        return sClass.getOrigClass();
    }
}
