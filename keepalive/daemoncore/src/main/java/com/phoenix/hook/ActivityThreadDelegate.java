package com.phoenix.hook;

import android.app.Application;
import android.app.Service;
import android.os.Handler;
import android.os.IBinder;
import android.os.IInterface;
import android.util.ArrayMap;

import com.phoenix.utils.L;

public class ActivityThreadDelegate {
    private static ReflectClass sClass;

    public static ReflectObjectField<IInterface> sPackageManager;
    public static ReflectObjectField<Handler> mH;
    public static ReflectObjectField<ArrayMap<IBinder, Service>> mServices;
    public static ReflectObjectField<Application> mInitialApplication;
    public static ReflectObjectField<Object> sCurrentActivityThread;
    public static ReflectMethod<Object> currentActivityThread;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    private static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.app.ActivityThread");

        try {
            sPackageManager = (ReflectObjectField<IInterface>) sClass.getDeclaredField(
                    "sPackageManager");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }

        try {
            mH = (ReflectObjectField<Handler>) sClass.getDeclaredField("mH");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }

        try {
            mServices = (ReflectObjectField<ArrayMap<IBinder, Service>>) sClass.getDeclaredField(
                    "mServices");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }

        try {
            mInitialApplication = (ReflectObjectField<Application>) sClass.getDeclaredField(
                    "mInitialApplication");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }

        try {
            sCurrentActivityThread = (ReflectObjectField<Object>) sClass.getDeclaredField(
                    "sCurrentActivityThread");
        } catch (NoSuchFieldException e) {
            L.e(e.toString());
        }

        try {
            currentActivityThread = sClass.getDeclaredMethod("currentActivityThread");
        } catch (NoSuchMethodException e) {
            L.e(e.toString());
        }
    }

    public static Class getOrigClass() {
        if (sClass == null) {
            return null;
        }
        return sClass.getOrigClass();
    }

    public static class H {
        public static ReflectClass sClass;

        static {
            try {
                load();
            } catch (Exception e) {
                L.e(e.toString());
            }
        }

        private static void load() throws ClassNotFoundException {
            sClass = ReflectClass.load("android.app.ActivityThread$H");
        }

        public static Class getOrigClass() {
            if (sClass == null) {
                return null;
            }
            return sClass.getOrigClass();
        }
    }
}
