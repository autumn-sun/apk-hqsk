package com.phoenix.utils;

import android.content.Context;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;

import com.phoenix.core.BuildConfig;

public class PackageUtils {

    public static String getPackageName(Context context, String apkPath) {
        PackageManager pm = context.getPackageManager();
        PackageInfo info = pm.getPackageArchiveInfo(apkPath, PackageManager.GET_ACTIVITIES);
        if (info != null) {
            ApplicationInfo appInfo = info.applicationInfo;
            String appName = pm.getApplicationLabel(appInfo).toString();
            String packageName = appInfo.packageName;
            String versionName = info.versionName;
            int versionCode = info.versionCode;
            if (BuildConfig.FORCE_LOG) {
                L.v("appName = " + appName + ", packageName = " + packageName + ", versionName = " + versionName + ", versionCode = " + versionCode);
            }
            return packageName;
        }
        return null;
    }

    public static boolean isPackageAvailable(Context context, String pkgName) {
        try {
            PackageInfo pi = context.getPackageManager().getPackageInfo(pkgName, 0);
            if (pi == null) {
                if (BuildConfig.FORCE_LOG) {
                    L.w("Package [" + pkgName + "] is not installed.");
                }
                return false;
            }
//            L.d(pi);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to isPackageAvailable [" + pkgName + "]: " + tr);
            }
            return false;
        }
        return true;
    }
}
