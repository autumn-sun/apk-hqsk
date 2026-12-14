package com.phoenix.hook;

import android.os.IInterface;

import com.phoenix.utils.L;

public class ApplicationPackageManagerDelegate {
    private static ReflectClass sClass;

    public static ReflectObjectField<IInterface> mPM;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    private static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.app.ApplicationPackageManager");

        try {
            mPM = (ReflectObjectField<IInterface>) sClass.getDeclaredField("mPM");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }
    }

    public static Class getOrigClass() {
        if (sClass == null) {
            return null;
        }
        return sClass.getOrigClass();
    }
}
