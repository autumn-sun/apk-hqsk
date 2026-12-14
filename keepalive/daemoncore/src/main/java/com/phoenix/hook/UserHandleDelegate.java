package com.phoenix.hook;

import com.phoenix.utils.L;

public class UserHandleDelegate {
    private static ReflectClass sClass;

    public static ReflectMethod<Integer> getUserId;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    public static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.os.UserHandle");

        try {
            getUserId = (ReflectMethod<Integer>) sClass.getDeclaredMethod("getUserId", int.class);
        } catch (NoSuchMethodException e) {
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
