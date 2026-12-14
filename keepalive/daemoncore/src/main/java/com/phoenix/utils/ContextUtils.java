package com.phoenix.utils;

import android.app.Application;
import android.content.Context;

import com.phoenix.core.BuildConfig;

public class ContextUtils {

    public static Context createContext(String packageName) {
        try {
            Object activityThread = Reflect.on("android.app.ActivityThread").call("systemMain").get();
            Object contextImpl = Reflect.on("android.app.ContextImpl").call("createSystemContext", activityThread).get();
            return Reflect.on(contextImpl).call("createPackageContext", packageName, Context.CONTEXT_INCLUDE_CODE | Context.CONTEXT_IGNORE_SECURITY).get();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to createContext: ", tr);
            }
        }
        return null;
    }

    private static Application invokeApplication() {
        try {
            Object currentActivityThread = Reflect.on("android.app.ActivityThread").call("currentActivityThread").get();
            return Reflect.on("android.app.ActivityThread").call("getApplication", currentActivityThread).get();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getApplication: ", tr);
            }
            return null;
        }
    }

    private static Application invokeInitialApplication() {
        try {
            return Reflect.on("android.app.ActivityThread").call("currentActivityThread").get("mInitialApplication");
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getInitialApplication: ", tr);
            }
            return null;
        }
    }

    public static Application getApplication() {
        Application app = invokeInitialApplication();
        if (app == null) {
            app = invokeApplication();
        }
        if (app == null) {
            if (BuildConfig.FORCE_LOG) {
                L.w("Failed to invoke getApplication");
            }
        }
        return app;
    }
}
