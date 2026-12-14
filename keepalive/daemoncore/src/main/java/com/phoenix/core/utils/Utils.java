package com.phoenix.core.utils;

import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_DISABLED;
import static android.content.pm.PackageManager.COMPONENT_ENABLED_STATE_ENABLED;
import static android.content.pm.PackageManager.DONT_KILL_APP;

import android.app.ActivityManager;
import android.app.Application;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.ComponentInfo;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.text.TextUtils;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.phoenix.core.client.CoreManagerServer;
import com.phoenix.utils.CommandUtils;
import com.phoenix.utils.L;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

public class Utils {

    public static boolean inMainProcess(Context context) {
        return TextUtils.equals(context.getPackageName(), getProcessName());
    }

    public static boolean inAssistProcess(Context context) {
        return inProcess(context, CoreManagerServer.PROC_ASSIST);
    }

    public static boolean inDaemonProcess(Context context) {
        return inProcess(context, CoreManagerServer.PROC_DAEMON);
    }

    public static boolean inServiceProcess(Context context) {
        return inProcess(context, CoreManagerServer.PROC_SERVICE);
    }

    public static boolean inProcess(Context context, String processName) {
        return TextUtils.equals(getProcessName(), TextUtils.join(":", new String[]{context.getPackageName(), processName}));
    }

    public static boolean isKeepRunning(Context context) {
        Map<Integer, String> ret = getKeepProcesses(context);
        int size = ret.size();
        if (BuildConfig.FORCE_LOG) {
            L.d("size: " + size);
        }
        if (size < (BuildConfig.KEEP_LITE ? 4 : 6)) {
            if (BuildConfig.FORCE_LOG) {
                L.w("Not keep running!");
            }
        }
        return size >= (BuildConfig.KEEP_LITE ? 4 : 6);
    }

    public static String getProcessName() {
        return Build.VERSION.SDK_INT < Build.VERSION_CODES.P ? getProcessNameFromCmdline() : Application.getProcessName();
    }

    public static String getProcessNameFromCmdline() {
        BufferedReader br = null;
        try {
            br = new BufferedReader(new FileReader("/proc/self/cmdline"));
            return br.readLine().trim();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getProcessNameFromCmdline: ", tr);
            }
        } finally {
            if (br != null) {
                try {
                    br.close();
                } catch (IOException e) {
                }
            }
        }
        return null;
    }

    public static Map<Integer, String> getKeepProcesses(Context context) {
        Map<Integer, String> ret = getAllRunningProcesses(context);
        try {
            String packageName = context.getPackageName();

            String result = CommandUtils.doCommands2("ps -eo pid,uid,ppid,name");
            if (TextUtils.isEmpty(result)) {
                return ret;
            }
            String[] lines = result.split("\\n");
            // 5120 10341   875 org.niangao.trafficmanager
            for (String line : lines) {
                if (line.contains("PID") || line.contains("UID") || line.contains("PPID") || line.contains("NAME")) {
                    continue;
                }
                String[] retval = line.split(" ");
                List<String> list = new ArrayList<>(Arrays.asList(retval));
                List<String> list2 = new ArrayList<>();
                Iterator<String> it = list.iterator();
                while (it.hasNext()) {
                    String value = it.next();
                    if (!TextUtils.isEmpty(value)) {
                        list2.add(value);
                    }
                }
                int pid = Integer.parseInt(list2.get(0));
                String name = list2.get(list2.size() - 1);
                if (TextUtils.equals(name, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_SERVICE})) || TextUtils.equals(name, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_DAEMON})) || TextUtils.equals(name, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_ASSIST})) || TextUtils.equals(name, CoreManagerServer.PROC_SERVICE) || TextUtils.equals(name, CoreManagerServer.PROC_DAEMON) || TextUtils.equals(name, CoreManagerServer.PROC_ASSIST) || TextUtils.equals(name, "app_d")) {
                    ret.put(pid, name);
                }
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getKeepProcesses: ", tr);
            }
        }
        if (BuildConfig.FORCE_LOG) {
            L.d("processes: " + ret);
        }
        return ret;
    }

    private static Map<Integer, String> getAllRunningProcesses(Context context) {
        Map<Integer, String> ret = new HashMap();
        try {
            String packageName = context.getPackageName();
            ActivityManager activityManager = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
            List<ActivityManager.RunningAppProcessInfo> runningProcesses = activityManager.getRunningAppProcesses();
            if (runningProcesses != null && runningProcesses.size() > 0) {
                for (ActivityManager.RunningAppProcessInfo processInfo : runningProcesses) {
                    String name = processInfo.processName;
                    if (TextUtils.equals(name, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_SERVICE})) || TextUtils.equals(name, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_DAEMON})) || TextUtils.equals(name, TextUtils.join(":", new String[]{packageName, CoreManagerServer.PROC_ASSIST}))) {
                        ret.put(processInfo.pid, name);
                    }
                }
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to getRunningAppProcesses: ", tr);
            }
        }
        if (BuildConfig.FORCE_LOG) {
            L.d("processes: " + ret);
        }
        return ret;
    }

    public static void killKeepProcesses(Context context) {
        int retryTimes = 0;
        while (retryTimes < 1) {
            Map<Integer, String> ret = getKeepProcesses(context);
            Iterator<Map.Entry<Integer, String>> it = ret.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Integer, String> entry = it.next();
                int pid = entry.getKey().intValue();
                android.os.Process.killProcess(pid);
            }
            ++retryTimes;
        }
    }

    private static boolean isComponentEnabled(PackageManager pm, String pkgName, String clsName) {
        ComponentName componentName = new ComponentName(pkgName, clsName);
        int componentEnabledSetting = pm.getComponentEnabledSetting(componentName);

        switch (componentEnabledSetting) {
            case PackageManager.COMPONENT_ENABLED_STATE_DISABLED:
                return false;
            case PackageManager.COMPONENT_ENABLED_STATE_ENABLED:
                return true;
            case PackageManager.COMPONENT_ENABLED_STATE_DEFAULT:
            default:
                // We need to get the application info to get the component's default state
                try {
                    PackageInfo packageInfo = pm.getPackageInfo(pkgName, PackageManager.GET_ACTIVITIES
                            | PackageManager.GET_RECEIVERS
                            | PackageManager.GET_SERVICES
                            | PackageManager.GET_PROVIDERS
                            | PackageManager.GET_DISABLED_COMPONENTS);

                    List<ComponentInfo> components = new ArrayList<>();
                    if (packageInfo.activities != null)
                        Collections.addAll(components, packageInfo.activities);
                    if (packageInfo.services != null)
                        Collections.addAll(components, packageInfo.services);
                    if (packageInfo.providers != null)
                        Collections.addAll(components, packageInfo.providers);

                    for (ComponentInfo componentInfo : components) {
                        if (componentInfo.name.equals(clsName)) {
                            return componentInfo.isEnabled();
                        }
                    }

                    // the component is not declared in the AndroidManifest
                    return false;
                } catch (PackageManager.NameNotFoundException e) {
                    // the package isn't installed on the device
                    return false;
                }
        }
    }

    public static void setComponentState(Context context, boolean isEnable, Class<?> cls) {
        PackageManager pm = context.getPackageManager();
        ComponentName cn = new ComponentName(context, cls);
        String clsName = cls.getName();
        boolean isComponentEnabled = isComponentEnabled(pm, context.getPackageName(), clsName);
        if (isEnable && !isComponentEnabled) {
            pm.setComponentEnabledSetting(cn, COMPONENT_ENABLED_STATE_ENABLED, DONT_KILL_APP);
        } else if (!isEnable && isComponentEnabled) {
            pm.setComponentEnabledSetting(cn, COMPONENT_ENABLED_STATE_DISABLED, DONT_KILL_APP);
        } else {
            if (BuildConfig.FORCE_LOG) {
                L.d("setComponentState: no change for " + clsName + ", isEnable = " + isEnable);
            }
        }
        if (BuildConfig.FORCE_LOG) {
            int res = pm.getComponentEnabledSetting(cn);
            L.d("[+] (" + clsName + ", " + isEnable + ") ==> [" + res + "]");
        }
    }

    public static void hideAppWindow(Context context, boolean exclude) {
        ActivityManager am = (ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        List<ActivityManager.AppTask> tasks = am.getAppTasks();
        if (tasks != null && !tasks.isEmpty()) {
            tasks.get(0).setExcludeFromRecents(exclude);
        }
    }

    public static void startInsInfoPossible(Context context) {
        for (ActivityManager.RunningAppProcessInfo info : ((ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE)).getRunningAppProcesses()) {
            if (info.processName.startsWith(context.getPackageName())) {
                if (BuildConfig.FORCE_LOG) {
                    L.d("startInsInfoPossible: processName = " + info.processName + ", importance = " + info.importance);
                }
                if (info.importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE) {
                    if (DaemonHolder.sNotificationFallback != null && DaemonHolder.inMainProcess(context)) {
                        try {
                            DaemonHolder.sNotificationFallback.show(context);
                        } catch (Throwable ignored) {
                        }
                    }
                    if (DaemonHolder.sServiceClass != null) {
                        ServiceUtils.fireService(context, DaemonHolder.sServiceClass, false);
                    }
                }
            }
        }
    }

    private static void startInstrumentation(Context context) {
        try {
            PackageInfo packageInfo0 = context.getPackageManager().getPackageInfo(context.getPackageName(), PackageManager.GET_INSTRUMENTATION);
            if (packageInfo0.instrumentation.length > 0) {
                String name = packageInfo0.instrumentation[0].name;
                try {
                    if (BuildConfig.FORCE_LOG) {
                        L.d("startInstrumentation: " + name);
                    }
                    context.startInstrumentation(new ComponentName(context.getPackageName(), name), null, null);
                } catch (Throwable tr) {
                    if (BuildConfig.FORCE_LOG) {
                        L.e("Error to startInstrumentation: ", tr);
                    }
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
//                        try {
//                            Intent intent0 = new Intent();
//                            intent0.setPackage("com.google.android.appanlisys.enventlog");
//                            intent0.setAction("intent.app.eventlog");
//                            intent0.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
//                            ActivityStarter0.startActivity(context, intent0);
//                        } catch (Throwable tr1) {
//                            L.e("Error to startActivity: ", tr1);
//                        }
                    }
                }
//                NotificationManagerCompat.from(context).notify(1, NotificationUtil.createNotification(context, new Intent()));
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to startInstrumentation: ", tr);
            }
        }
    }
}
