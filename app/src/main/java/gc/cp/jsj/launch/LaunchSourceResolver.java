package gc.cp.jsj.launch;

import android.app.Activity;
import android.app.ComponentCaller;
import android.net.Uri;
import android.os.Build;

import java.net.URI;

import gc.cp.jsj.logging.AppLog;

/** Best-effort launch-source metadata. Referrers are caller-controlled, not authentication. */
public final class LaunchSourceResolver {
    private LaunchSourceResolver() {}

    /** For a new intent, call after setIntent(), synchronously inside onNewIntent(). */
    public static String resolve(Activity activity, boolean newIntent) {
        String caller = "";
        String launchedFrom = "";
        String callingPackage = "";
        String referrer = "";
        AppLog.d(AppLog.Category.SOURCE, "source.context", "sdk=" + Build.VERSION.SDK_INT + " newIntent=" + newIntent);
        if (Build.VERSION.SDK_INT >= 35) {
            try {
                ComponentCaller identity = newIntent ? activity.getCurrentCaller() : activity.getCaller();
                if (identity != null) caller = identity.getPackage();
            } catch (RuntimeException error) {
                AppLog.w(AppLog.Category.SOURCE, "source.componentCaller", "调用方身份不可用", error);
            }
        }
        AppLog.d(AppLog.Category.SOURCE, "source.componentCaller",
                Build.VERSION.SDK_INT < 35 ? "unsupported (requires API 35)" : String.valueOf(caller));
        // API 34 exposes the initial launcher when its identity is shared. Never reuse it for a new intent.
        if (Build.VERSION.SDK_INT >= 34 && !newIntent) {
            try {
                launchedFrom = activity.getLaunchedFromPackage();
            } catch (RuntimeException error) {
                AppLog.w(AppLog.Category.SOURCE, "source.launchedFromPackage", "初始来源身份不可用", error);
            }
        }
        AppLog.d(AppLog.Category.SOURCE, "source.launchedFromPackage", newIntent ? "skipped for new intent"
                : Build.VERSION.SDK_INT < 34 ? "unsupported (requires API 34)" : String.valueOf(launchedFrom));
        if (!newIntent) {
            try {
                callingPackage = activity.getCallingPackage();
            } catch (RuntimeException error) {
                AppLog.w(AppLog.Category.SOURCE, "source.callingPackage", "结果调用方不可用", error);
            }
        }
        AppLog.d(AppLog.Category.SOURCE, "source.callingPackage",
                newIntent ? "skipped for new intent" : String.valueOf(callingPackage));
        try {
            Uri uri = activity.getReferrer();
            if (uri != null) referrer = uri.toString();
        } catch (RuntimeException error) {
            AppLog.w(AppLog.Category.SOURCE, "source.referrer", "Referrer 读取失败", error);
        }
        AppLog.d(AppLog.Category.SOURCE, "source.referrer", referrer);
        // getCallingPackage() may still describe the original launch during onNewIntent().
        String source = select(caller, launchedFrom, callingPackage, referrer);
        AppLog.d(AppLog.Category.SOURCE, "source.selected", "packageName=" + source);
        return source;
    }

    public static String select(String componentCaller, String callingPackage, String referrer) {
        return select(componentCaller, "", callingPackage, referrer);
    }

    public static String select(String componentCaller, String launchedFrom, String callingPackage, String referrer) {
        String name = normalizePackage(componentCaller);
        if (!name.isEmpty()) return name;
        name = normalizePackage(launchedFrom);
        if (!name.isEmpty()) return name;
        name = normalizePackage(callingPackage);
        if (!name.isEmpty()) return name;
        if (referrer == null || referrer.isEmpty()) return "";
        try {
            URI uri = URI.create(referrer);
            if (!"android-app".equalsIgnoreCase(uri.getScheme())) return "";
            return normalizePackage(uri.getAuthority());
        } catch (IllegalArgumentException ignored) {
            return "";
        }
    }

    public static String normalizePackage(String value) {
        if (value == null) return "";
        String name = value.trim();
        return name.matches("[A-Za-z_][A-Za-z0-9_]*(\\.[A-Za-z_][A-Za-z0-9_]*)*") ? name : "";
    }
}
