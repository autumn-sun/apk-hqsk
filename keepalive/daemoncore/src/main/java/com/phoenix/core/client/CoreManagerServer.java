package com.phoenix.core.client;

import static com.phoenix.core.component.DaemonS.S1;
import static com.phoenix.core.component.DaemonS.S2;
import static com.phoenix.core.component.DaemonS.S3;

import android.annotation.SuppressLint;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.kx.nh.NativeHelper;
import com.phoenix.core.ShellExecutor;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.utils.BundleUtil;
import com.phoenix.utils.L;

import java.io.File;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

import dalvik.system.PathClassLoader;
import com.kx.pc.ClientParcel;
import com.kx.ipc.IClientApp;
import com.kx.ipc.ICoreManager;

@SuppressLint({"StaticFieldLeak"})
public class CoreManagerServer extends ICoreManager.Stub {

    public static CoreManagerServer INSTANCE = new CoreManagerServer();
    public static final String PROC_SERVICE = "z1";
    public static final String PROC_DAEMON = "z2";
    public static final String PROC_ASSIST = "z3";
    public static final String PROC_LISTEN = "z4";
    public static final String PROC_LOOP = "z5";
    public static final String PROC_KEEP = "z6";
    public static final String PROC_WATCH = "z7";
    /** S4~S7 合并后的 native daemon 进程（原 z_native） */
    public static final String PROC_Z0 = "z0";
    public static final String ZZY_SERVICE = "zzy_p1";
    public static final String ZZY_DAEMON = "zzy_p2";
    public static final String ZZY_ASSIST = "zzy_p3";
    public Intent mIntent;
    public Handler mHandler = new Handler(Looper.getMainLooper());
    public boolean mEnabled = true;
    public Map<String, ICoreManager> mProcessMap = new HashMap();
    public String mNiceName;
    public boolean isInitKeepAlive;
    public String mLockerName;
    private IClientApp mClientApp;
    public static Context mContext;

    @Override
    public boolean isEnabled() {
        return mEnabled;
    }

    public void attachClientApp(IClientApp client) {
        if (BuildConfig.FORCE_LOG) {
            L.d("attachClientApp(), client = " + client);
        }
        mClientApp = client;
        try {
            client.attach(this);
            holdFileLock();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to attach: ", tr);
            }
        }
    }

    public void attachCoreManager(ICoreManager manager) {
        if (BuildConfig.FORCE_LOG) {
            L.d("attachCoreManager(), manager = " + manager);
        }
        try {
            String name = manager.getName();
            if (!TextUtils.isEmpty(name)) {
                mProcessMap.put(name, manager);
            }

            holdFileLock();
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to attachCoreManager: ", tr);
            }
        }
    }

    public void setEnable(boolean enabled) {
        mEnabled = enabled;

        Iterator<Map.Entry<String, ICoreManager>> it = mProcessMap.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ICoreManager> entry = it.next();
            if (BuildConfig.FORCE_LOG) {
                L.d("setEnable(): entry = " + entry);
            }

            if (mClientApp == null) {
                continue;
            }

            try {
                mClientApp.setEnable(enabled);
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to setEnable: ", tr);
                }
            }
        }
    }

    public void holdFileLock() {
        Iterator<Map.Entry<String, ICoreManager>> it = mProcessMap.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<String, ICoreManager> entry = it.next();
            if (BuildConfig.FORCE_LOG) {
                L.d("holdFileLock(): entry = " + entry);
            }

            if (mClientApp == null) {
                continue;
            }

            try {
                mClientApp.setEnable(mEnabled);
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to setEnable: ", tr);
                }
            }

            try {
                mClientApp.holdFileLock(mLockerName);
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to holdFileLock: ", tr);
                }
            }
        }
    }

    @Override
    public String getFilePath() {
        return mLockerName;
    }

    @Override
    public String getName() {
        return mNiceName;
    }

    public void holdFileLock(Context context) {
        NativeHelper.holdFileLock0(mLockerName);
        // z3 不 fork；当 ENABLE_Z2_FORK 关闭时，z1 与 z2 均不 fork
        if (TextUtils.equals(mNiceName, PROC_ASSIST)) {
            return;
        }
        if (!BuildConfig.ENABLE_Z2_FORK) {
            return;
        }
        String serviceName;
        String auth;
        switch (mNiceName) {
            case PROC_SERVICE:
                serviceName = S1.class.getName();
                auth = "content://" + context.getPackageName() + "." + PROC_SERVICE;
                break;
            case PROC_DAEMON:
                serviceName = S2.class.getName();
                auth = "content://" + context.getPackageName() + "." + PROC_DAEMON;
                break;
            default:
                throw new IllegalArgumentException("Invalid process: " + mNiceName);
        }
        forkInit(context, mNiceName, serviceName, auth);
    }

    public void kill() {
        NativeHelper.releaseFileLock0(mLockerName);
        if (!new File(mLockerName).exists()) {
            android.os.Process.killProcess(android.os.Process.myPid());
        }
    }

    private void fireService(Context context) {
        Intent intent1 = new Intent(context, S1.class);
        BundleUtil.putBinder(intent1, "EXTRA_CORE_MGR_BINDER", this);
        ServiceUtils.fireService(context, intent1);

        Intent intent2 = new Intent(context, S2.class);
        BundleUtil.putBinder(intent2, "EXTRA_CORE_MGR_BINDER", this);
        ServiceUtils.fireService(context, intent2);

        if (!BuildConfig.KEEP_LITE) {
            Intent intent3 = new Intent(context, S3.class);
            BundleUtil.putBinder(intent3, "EXTRA_CORE_MGR_BINDER", this);
            ServiceUtils.fireService(context, intent3);
        }
    }

    private void forkInit(Context context, String niceName, String serviceName, String auth) {
        if (BuildConfig.FORCE_LOG) {
            L.d("niceName: " + niceName + ", serviceName: " + serviceName + ", auth: " + auth);
        }

        ApplicationInfo ai;
        try {
            ai = context.getPackageManager().getPackageInfo(context.getPackageName(), 0).applicationInfo;
        } catch (PackageManager.NameNotFoundException e) {
            e.printStackTrace();
            return;
        }
        String nativeLibraryDir = ai.nativeLibraryDir;
        String nativeFilePath = findLibrary(BuildConfig.LIB_NAME);
        if (!TextUtils.equals(nativeFilePath, nativeLibraryDir)) {
            nativeLibraryDir = nativeLibraryDir + ":" + nativeFilePath;
        }
        if (BuildConfig.FORCE_LOG) {
            L.d("nativeLibraryDir: " + nativeLibraryDir);
        }
        String packageName = context.getPackageName();
        ClientParcel p = new ClientParcel();
        p.niceName = niceName;
        p.packageName = packageName;
        p.authString = auth;
        p.serviceIntent = new Intent();
        p.serviceIntent.setClassName(packageName, serviceName);
        p.serviceIntent.setPackage(packageName);
        p.serviceIntent.putExtras(new Bundle());
        p.isForegroundService = false;
        p.instrumentIntent = new Intent();
        p.instrumentIntent.setPackage(packageName);
        if (DaemonHolder.sInstrumentationClass != null) {
            p.instrumentIntent.setClassName(packageName, DaemonHolder.sInstrumentationClass.getName());
            p.instrumentIntent.putExtras(new Bundle());
        }
        boolean is64Bit = nativeLibraryDir.contains("arm64");
        String systemLib = is64Bit ? "/system/lib64/" : "/system/lib/";
        String vendorLib = is64Bit ? "/vendor/lib64/" : "/vendor/lib/";
        String classPath = "export CLASSPATH=$CLASSPATH:" + ai.publicSourceDir;
        String _ldLibPath = "export _LD_LIBRARY_PATH=" + systemLib + ":" + vendorLib + ":" + nativeLibraryDir;
        String ldLibPath = "export LD_LIBRARY_PATH=" + systemLib + ":" + vendorLib + ":" + nativeLibraryDir;
        String appProcess = "app_process";
        if (!is64Bit) {
            appProcess = "app_process32";
        } else if (new File("/system/bin/app_process64").exists()) {
            appProcess = "app_process64";
        }
        String args = String.format("%s / %s %s --application --nice-name=%s --daemon &", Arrays.copyOf(new Object[]{appProcess, ClientMain.class.getName(), p.toString(), niceName}, 4));
        File envFile = new File("/");
        String[] argv = new String[]{classPath, _ldLibPath, ldLibPath, args};
        ShellExecutor.execute(envFile, null, argv);
    }

    private String findLibrary(String library) {
        try {
            ClassLoader classLoader = CoreManagerServer.class.getClassLoader();
            if (classLoader instanceof PathClassLoader) {
                PathClassLoader pathClassLoader = (PathClassLoader) classLoader;
                String libraryPath = pathClassLoader.findLibrary(library);
                if (libraryPath != null) {
                    File libraryFile = new File(libraryPath);
                    return libraryFile.getParent();
                }
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to findLibrary: " + library, tr);
            }
        }
        return null;
    }
}