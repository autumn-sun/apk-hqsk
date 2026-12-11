package gc.cp.jsj.logging;

import android.util.Log;

import gc.cp.jsj.BuildConfig;

/** Stable tag across application IDs; each record carries a category and a specific operation. */
public final class AppLog {
    public static final String TAG = "yuyong";
    private static final int CHUNK_CHARACTERS = 1000;

    public enum Category {
        SCHEME("入口/Scheme"),
        SOURCE("入口/来源"),
        CONSENT("启动/隐私"),
        LAUNCH("启动/页面"),
        ADS_INIT("广告/初始化"),
        ADS_DEMO("广告/Demo"),
        ADS_SPLASH("广告/开屏"),
        ADS_TABS("广告/Tab切换"),
        OAID("设备/OAID"),
        CONFIG_API("接口/万能配置"),
        EVENT_API("接口/事件埋点"),
        AD_TRACKING("接口/广告埋点"),
        TRACKER_INIT("埋点/初始化"),
        ATTRIBUTION("归因/缓存"),
        RISK("风控/流程"),
        WEBVIEW("网页/加载"),
        RECIPE("菜谱/本地"),
        RECIPE_IMAGE("菜谱/图片");

        final String label;
        Category(String label) { this.label = label; }
    }

    private AppLog() {}

    public static void d(Category category, String operation, String value) {
        print(Log.DEBUG, category, operation, value);
    }

    public static void w(Category category, String operation, String value) {
        print(Log.WARN, category, operation, value);
    }

    public static void w(Category category, String operation, String value, Throwable error) {
        if (!BuildConfig.DEBUG) return;
        print(Log.WARN, category, operation, value + "\n" + Log.getStackTraceString(error));
    }

    public static void e(Category category, String operation, String value) {
        print(Log.ERROR, category, operation, value);
    }

    private static void print(int priority, Category category, String operation, String value) {
        if (!BuildConfig.DEBUG) return;
        int part = 1;
        // Prefix every line, including exception details, while keeping long Unicode data intact.
        for (String line : String.valueOf(value).split("\n", -1)) {
            if (line.isEmpty()) {
                emit(priority, category, operation, part++, "");
                continue;
            }
            for (int start = 0; start < line.length(); part++) {
                int end = Math.min(start + CHUNK_CHARACTERS, line.length());
                if (end < line.length() && Character.isHighSurrogate(line.charAt(end - 1))) end--;
                emit(priority, category, operation, part, line.substring(start, end));
                start = end;
            }
        }
    }

    private static void emit(int priority, Category category, String operation, int part, String value) {
        Log.println(priority, TAG, "[" + category.label + "] " + operation + " [" + part + "] = " + value);
    }
}
