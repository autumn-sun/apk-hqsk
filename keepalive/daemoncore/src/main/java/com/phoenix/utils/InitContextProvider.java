package com.phoenix.utils;

import android.content.Context;

import com.phoenix.core.BuildConfig;

import java.lang.reflect.Field;
import java.lang.reflect.Method;

public class InitContextProvider {
    public static Context tryToCreateContextForBindingApp() {
        try {
            Class class0 = Class.forName("android.app.LoadedApk");
            Class class1 = Class.forName("android.app.ActivityThread");
            Method method0 = class1.getMethod("currentActivityThread");
            Field field0 = class1.getDeclaredField("mBoundApplication");
            field0.setAccessible(true);
            Field field1 = Class.forName("android.app.ActivityThread$AppBindData").getDeclaredField("info");
            field1.setAccessible(true);
            Method method1 = Class.forName("android.app.ContextImpl").getDeclaredMethod("createAppContext", class1, class0);
            method1.setAccessible(true);
            Object object0 = method0.invoke(null);
            Object object1 = method1.invoke(null, object0, field1.get(field0.get(object0)));
            tryToInitializeBasicInstrumentationForStartActivity(class1, object0);
            return (Context) object1;
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to tryToCreateContextForBindingApp: ", tr);
            }
            return null;
        }
    }

    private static void tryToInitializeBasicInstrumentationForStartActivity(Class class0, Object object0) {
        try {
            Field field0 = class0.getDeclaredField("mInstrumentation");
            field0.setAccessible(true);
            field0.set(object0, Class.forName("android.app.Instrumentation").getDeclaredConstructor().newInstance());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to tryToInitializeBasicInstrumentationForStartActivity: ", tr);
            }
        }
    }
}