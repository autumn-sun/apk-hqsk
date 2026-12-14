package com.phoenix.hook;

import com.phoenix.utils.L;

public class SingletonDelegate {
    private static ReflectClass sClass;

    public static ReflectObjectField mInstance;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    private static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.util.Singleton");

        try {
            mInstance = (ReflectObjectField) sClass.getDeclaredField("mInstance");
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
