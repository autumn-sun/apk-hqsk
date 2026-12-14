package com.phoenix.core.client;

import static android.os.Process.*;

import android.content.Context;
import android.os.Build;
import android.os.IBinder;

import com.phoenix.core.BuildConfig;
import com.kx.nh.NativeHelper;
import com.phoenix.core.VDisplay;
import com.phoenix.core.utils.ContentProviderUtils;
import com.phoenix.core.utils.ForegroundServiceUtils;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.core.utils.SmartPowerEnv;
import com.phoenix.core.utils.SmartPowerQuietPrefs;
import com.phoenix.utils.L;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import com.kx.pc.ClientParcel;
import com.kx.ipc.IClientApp;
import com.kx.ipc.ICoreManager;

public class ClientAppServer extends IClientApp.Stub {

    public final List<String> filepathList;
    public final ClientParcel mClientParcel;
    public boolean mEnabled;
    public ICoreManager mCoreManager;
    public Context mContext;

    public ClientAppServer(Context context0, ClientParcel clientParcel0) {
        mContext = context0;
        mClientParcel = clientParcel0;
        filepathList = new ArrayList();
    }

    @Override
    public void holdFileLock(String filePath) {
        if (BuildConfig.FORCE_LOG) {
            L.d("holdFileLock(): serviceIntent = " + mClientParcel.serviceIntent);
        }

        if (!mEnabled) {
            if (filepathList.contains(filePath)) {
                new File(filePath).delete();
                killProcess(myPid());
            }
            return;
        }

        if (filepathList.contains(filePath)) {
            return;
        }

        filepathList.add(filePath);

        boolean requireForeground = mClientParcel.isForegroundService
                && ForegroundServiceUtils.requireForegroundForStart(mContext);
        ContentProviderUtils.setParcelData(mClientParcel.authString);
        ServiceUtils.setParcelData(mClientParcel.serviceIntent, mClientParcel.packageName, requireForeground);

        Thread t = new Thread(() -> {
            if (NativeHelper.waitFileLock0(filePath)) {
                if (BuildConfig.FORCE_LOG) {
                    L.d("[!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!!] reborn!! : " + mClientParcel.string());
                }
                final boolean spBg = SmartPowerEnv.isMiuiSmartPower(mContext)
                        && SmartPowerQuietPrefs.isSmartPowerBackground(mContext);
                // SmartPower 后台：跳过 z-process 自身 CP query（避免在 MMPlugin 健康检查前提早启动
                // z-process 导致 isHealthy=true 误判，进而跳过 clearSmartPowerBackground+onRevivalForced）。
                // 只 fire wakeMainProcess(otvgwpssh) → MMPlugin.onCreate → clearFlag → onRevivalForced。
                if (!spBg) {
                    ContentProviderUtils.openContentUri(mClientParcel.authString);
                }
                ContentProviderUtils.wakeMainProcess(mClientParcel.packageName);
                if (spBg) {
                    return;
                }
                VDisplay.INSTANCE.ensureShown(mContext);
                ServiceUtils.fireService(mContext, mClientParcel.serviceIntent, requireForeground);
            }
        });
        t.setPriority(Thread.MAX_PRIORITY);
        setThreadPriority(/*-20*/THREAD_PRIORITY_URGENT_AUDIO);
        t.start();
    }

    @Override
    public boolean isEnabled() {
        return mEnabled;
    }

    @Override
    public void attach(IBinder binder) {
        try {
            mCoreManager = ICoreManager.Stub.asInterface(binder);
//            L.d("mCoreManager: " + mCoreManager);
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to attach: ", tr);
            }
        }
    }

    @Override
    public void setEnable(boolean enabled) {
        mEnabled = enabled;
    }
}