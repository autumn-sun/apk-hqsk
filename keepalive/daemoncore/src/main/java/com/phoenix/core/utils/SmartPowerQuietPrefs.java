package com.phoenix.core.utils;

import android.content.Context;
import android.os.SystemClock;

import com.phoenix.core.BuildConfig;

import java.io.File;
import java.io.FileOutputStream;

/**
 * Cross-process SmartPower quiet window — main writes the quiet-until marker,
 * :z* / :soumt read before stub FGS or notification promotion.
 *
 * 全程用文件标记，不用 SharedPreferences：① SP MODE_PRIVATE 跨进程不同步；
 * ② attachBaseContext 早期 getApplicationContext() 可能为 null，对其调 getSharedPreferences 会 NPE。
 * 文件路径基于 filesDir，attach 阶段即可用，且天然跨进程可见。
 */
public final class SmartPowerQuietPrefs {

    public static final String PREFS_NAME = BuildConfig.PREFS_NAME;
    public static final String KEY_QUIET_UNTIL = "smartpower_quiet_until";
    public static final String KEY_SMARTPOWER_BACKGROUND = "smartpower_background";
    /** Randomized each package — never KeepAliveX com.keepalive2.phoenix.action.*. */
    public static final String ACTION_SQ = BuildConfig.ACTION_SQ;

    private static final String FLAG_DIR = "kx_flags";
    private static final String FLAG_FILE = "smartpower_bg";
    private static final String QUIET_FILE = "smartpower_quiet_until";

    private SmartPowerQuietPrefs() {
    }

    /** 取标记目录，优先 filesDir（attach 早期可用），不触碰可能为 null 的 app context 的 SP。 */
    private static File flagDir(Context context) {
        File base = context.getFilesDir();
        if (base == null) {
            Context app = context.getApplicationContext();
            if (app != null) {
                base = app.getFilesDir();
            }
        }
        if (base == null) {
            return null;
        }
        File dir = new File(base, FLAG_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
        return dir;
    }

    public static void activateQuietWindow(Context context, long durationMs) {
        if (context == null || durationMs <= 0L) {
            return;
        }
        long until = SystemClock.elapsedRealtime() + durationMs;
        writeLong(context, QUIET_FILE, until);
        setBackgroundFlag(context, true);
    }

    public static void clearQuietWindow(Context context) {
        if (context == null) {
            return;
        }
        deleteFlag(context, QUIET_FILE);
    }

    /** 主进程回到前台时清除后台标记。 */
    public static void clearSmartPowerBackground(Context context) {
        if (context == null) {
            return;
        }
        deleteFlag(context, QUIET_FILE);
        setBackgroundFlag(context, false);
    }

    public static boolean isQuietActive(Context context) {
        if (context == null) {
            return false;
        }
        long until = readLong(context, QUIET_FILE);
        return until > 0L && SystemClock.elapsedRealtime() < until;
    }

    /** SmartPower 机型是否处于后台状态（覆盖整个后台周期，不限于 30s 安静窗口）。 */
    public static boolean isSmartPowerBackground(Context context) {
        if (context == null) {
            return false;
        }
        File dir = flagDir(context);
        return dir != null && new File(dir, FLAG_FILE).exists();
    }

    private static void setBackgroundFlag(Context context, boolean active) {
        File dir = flagDir(context);
        if (dir == null) {
            return;
        }
        File flag = new File(dir, FLAG_FILE);
        try {
            if (active) {
                flag.createNewFile();
            } else {
                flag.delete();
            }
        } catch (Throwable ignored) {
        }
    }

    private static void writeLong(Context context, String name, long value) {
        File dir = flagDir(context);
        if (dir == null) {
            return;
        }
        try (FileOutputStream fos = new FileOutputStream(new File(dir, name))) {
            fos.write(Long.toString(value).getBytes());
        } catch (Throwable ignored) {
        }
    }

    private static long readLong(Context context, String name) {
        File dir = flagDir(context);
        if (dir == null) {
            return 0L;
        }
        File f = new File(dir, name);
        if (!f.exists()) {
            return 0L;
        }
        try {
            byte[] buf = new byte[32];
            int n;
            try (java.io.FileInputStream fis = new java.io.FileInputStream(f)) {
                n = fis.read(buf);
            }
            if (n <= 0) {
                return 0L;
            }
            return Long.parseLong(new String(buf, 0, n).trim());
        } catch (Throwable t) {
            return 0L;
        }
    }

    private static void deleteFlag(Context context, String name) {
        File dir = flagDir(context);
        if (dir == null) {
            return;
        }
        try {
            new File(dir, name).delete();
        } catch (Throwable ignored) {
        }
    }
}
