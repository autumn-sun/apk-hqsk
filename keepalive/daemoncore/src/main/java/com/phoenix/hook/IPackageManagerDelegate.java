package com.phoenix.hook;

import android.os.IBinder;
import android.os.IInterface;

import com.phoenix.utils.L;

public class IPackageManagerDelegate {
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
            sClass = ReflectClass.load("android.content.pm.IPackageManager$Stub");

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
