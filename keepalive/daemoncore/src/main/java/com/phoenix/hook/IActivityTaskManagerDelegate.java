package com.phoenix.hook;

import android.os.IBinder;
import android.os.IInterface;

import com.phoenix.utils.L;

public class IActivityTaskManagerDelegate {

    private static ReflectClass sClass;

    public static ReflectObjectField IActivityTaskManagerSingleton;

    static {
        try {
            load();
        } catch (Exception e) {
            L.e(e.toString());
        }
    }

    private static void load() throws ClassNotFoundException {
        sClass = ReflectClass.load("android.app.ActivityTaskManager");

        try {
            IActivityTaskManagerSingleton = (ReflectObjectField) sClass.getDeclaredField(
                    "IActivityTaskManagerSingleton");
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

    public static class Stub {
        private static ReflectClass sClass;

        public static ReflectMethod<IInterface> asInterface;

        static {
            try {
                load();
            } catch (Exception e) {
                L.e(e.toString());
            }
        }

        private static void load() throws ClassNotFoundException {
            sClass = ReflectClass.load("android.app.IActivityTaskManager$Stub");

            try {
                asInterface = (ReflectMethod<IInterface>) sClass.getDeclaredMethod("asInterface",
                        IBinder.class);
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
    }
}
