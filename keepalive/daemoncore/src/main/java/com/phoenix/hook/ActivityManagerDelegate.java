package com.phoenix.hook;

import android.os.Build;
import android.os.IInterface;

import com.phoenix.utils.L;

public class ActivityManagerDelegate {
    private static ReflectClass sClass;

    public static ReflectObjectField IActivityManagerSingleton;
    public static ReflectMethod<IInterface> getService;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    private static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.app.ActivityManager");

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            try {
                getService = sClass.getDeclaredMethod("getService");
            } catch (NoSuchMethodException e) {
                L.e(e.toString());
            }

            try {
                IActivityManagerSingleton = (ReflectObjectField) sClass.getDeclaredField(
                        "IActivityManagerSingleton");
            } catch (NoSuchFieldException e) {
                L.e(e.toString());
            }
        }
    }

    public static Class getOrigClass() {
        if (sClass == null) {
            sClass = null;
        }
        return sClass.getOrigClass();
    }
}
