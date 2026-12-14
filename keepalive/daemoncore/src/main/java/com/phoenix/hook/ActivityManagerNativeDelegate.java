package com.phoenix.hook;

import android.os.Build;
import android.os.IInterface;

import com.phoenix.utils.L;

public class ActivityManagerNativeDelegate {
    private static ReflectClass sClass;

    public static ReflectObjectField gDefault;
    public static ReflectMethod<IInterface> getDefault;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    private static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.app.ActivityManagerNative");

        try {
            getDefault = (ReflectMethod<IInterface>) sClass.getDeclaredMethod("getDefault");
        } catch (NoSuchMethodException e) {
            L.e(e.toString());
        }

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.N_MR1) {
            try {
                gDefault = (ReflectObjectField) sClass.getDeclaredField("gDefault");
            } catch (NoSuchFieldException e) {
                L.e(e.toString());
            }
        }
    }

    public static Class getOrigClass() {
        if (sClass == null) {
            return null;
        }
        return sClass.getOrigClass();
    }
}
