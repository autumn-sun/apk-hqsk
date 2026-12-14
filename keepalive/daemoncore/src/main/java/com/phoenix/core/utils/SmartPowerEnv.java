package com.phoenix.core.utils;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.TextUtils;

import java.lang.reflect.Method;

/**
 * 运行时判定是否为 MIUI SmartPower 机型（MIUI 12+ / com.miui.powerkeeper）。
 *
 * <p>SmartPower 机型走「退后台安静 → 休眠 → add to whitelist」模型（不长期钉前台服务，
 * 让 :z* 进程降到 background/idle/hibernation 由系统软白名单复活）；其它 ROM / 旧版本则
 * 保留经典 FGS 死扛矩阵。判别只用于决定保活策略分支，不改变 keep level 本身。
 *
 * <p>关键信号是「有没有 SmartPower / powerkeeper」，而非 freezer 开关：本机
 * {@code persist.sys.smartpower.fz.enable=false}（硬冻结关）但 hibernation/whitelist
 * 软管控仍在生效。
 */
public final class SmartPowerEnv {

    private static final String POWERKEEPER_PKG = "com.miui.powerkeeper";
    /** MIUI 12 起 SmartPower 休眠/白名单机制成型。 */
    private static final int MIN_MIUI_VERSION_CODE = 12;

    private static volatile Boolean sMiuiSmartPower;

    private SmartPowerEnv() {
    }

    /** 是否为 MIUI SmartPower 机型（结果缓存，跨调用稳定）。 */
    public static boolean isMiuiSmartPower(Context context) {
        Boolean cached = sMiuiSmartPower;
        if (cached != null) {
            return cached;
        }
        boolean result = compute(context);
        sMiuiSmartPower = result;
        return result;
    }

    private static boolean compute(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return false;
        }
        if (!isXiaomiBrand()) {
            return false;
        }
        int miuiCode = miuiVersionCode();
        if (miuiCode >= MIN_MIUI_VERSION_CODE) {
            return true;
        }
        // version code 读不到时回退到 powerkeeper 包存在性
        if (miuiCode < 0) {
            return hasPowerkeeper(context);
        }
        return false;
    }

    private static boolean isXiaomiBrand() {
        String brand = lower(Build.BRAND);
        String manu = lower(Build.MANUFACTURER);
        return brand.contains("xiaomi") || brand.contains("redmi")
                || manu.contains("xiaomi") || manu.contains("redmi");
    }

    private static int miuiVersionCode() {
        String v = getProp("ro.miui.ui.version.code");
        if (TextUtils.isEmpty(v)) {
            return -1;
        }
        try {
            return Integer.parseInt(v.trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static boolean hasPowerkeeper(Context context) {
        if (context == null) {
            return false;
        }
        try {
            context.getApplicationContext().getPackageManager()
                    .getPackageInfo(POWERKEEPER_PKG, 0);
            return true;
        } catch (PackageManager.NameNotFoundException e) {
            return false;
        } catch (Throwable t) {
            return false;
        }
    }

    @SuppressLint("PrivateApi")
    private static String getProp(String key) {
        try {
            Class<?> clz = Class.forName("android.os.SystemProperties");
            Method get = clz.getMethod("get", String.class, String.class);
            return (String) get.invoke(clz, key, "");
        } catch (Throwable t) {
            return "";
        }
    }

    private static String lower(String s) {
        return s == null ? "" : s.toLowerCase();
    }
}
