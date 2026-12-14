package com.phoenix.hook;

import android.os.IBinder;

import com.phoenix.utils.L;

import java.util.HashMap;

public final class ServiceManagerDelegate {
    private static ReflectClass sClass;

    public static ReflectObjectField<HashMap<String, IBinder>> sCache;
    public static ReflectMethod<IBinder> getService;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    private static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.os.ServiceManager");

        try {
            sCache = (ReflectObjectField<HashMap<String, IBinder>>) sClass.getDeclaredField(
                    "sCache");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }
        try {
            getService = (ReflectMethod<IBinder>) sClass.getDeclaredMethod("getService",
                    String.class);
        } catch (NoSuchMethodException e) {
            L.e(e.toString());
        }
    }

    public static ReflectClass getOrigClass() {
        if (sClass == null) {
            sClass = null;
        }
        return sClass;
    }
}
