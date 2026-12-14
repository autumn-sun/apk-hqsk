package com.phoenix.core.client;

import android.content.Context;
import android.os.Looper;
import android.os.Parcel;
import android.util.Base64;


import android.os.Build;

import com.phoenix.core.BuildConfig;
import com.kx.nh.NativeHelper;
import com.phoenix.core.VDisplay;
import com.phoenix.core.utils.ForegroundServiceUtils;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.utils.BundleUtil;
import com.phoenix.utils.ContextUtils;
import com.phoenix.utils.L;
import com.phoenix.utils.Reflect;

import java.util.Arrays;
import com.kx.pc.ClientParcel;

public class ClientMain {

    public static void main(String[] arr_s) {
        if (BuildConfig.FORCE_LOG) {
            L.v("[$] : " + Arrays.toString(arr_s));
        }
        ClientParcel clientParcel = null;
        Parcel _data = Parcel.obtain();
        try {
            byte[] arr_b = Base64.decode(arr_s[0], 2);
            _data.unmarshall(arr_b, 0, arr_b.length);
            _data.setDataPosition(0);
            clientParcel = ClientParcel.CREATOR.createFromParcel(_data);
            if (BuildConfig.FORCE_LOG) {
                L.d("main(): clientParcel = " + clientParcel.string());
            }
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to call main: ", tr);
            }
        } finally {
            _data.recycle();
        }

        try {
            NativeHelper.setSid();

            try {
                Reflect.on("android.os.Process").call("setArgV0", "system");
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to invoke setArgV0", tr);
                }
            }

            Looper.prepareMainLooper();

            try {
                Context context = ContextUtils.createContext(clientParcel.packageName);
                VDisplay.INSTANCE.ensureShown(context);
                ClientAppServer clientAppServer = new ClientAppServer(context, clientParcel);
                BundleUtil.putBinder(clientParcel.serviceIntent, "EXTRA_CLIENT_BINDER", clientAppServer);
                boolean requireForeground = clientParcel.isForegroundService
                        && ForegroundServiceUtils.requireForegroundForStart(context);
                ServiceUtils.fireService(context, clientParcel.serviceIntent, requireForeground);
                // 极简 native watchdog: fork+setsid+system伪装, flock(zzy_p1)阻塞,
                // z1被force-stop杀→锁释放→瞬间raw binder openContentUri(caller=null)
                String lockFile = new java.io.File(context.getFilesDir(), "zzy_p1").getAbsolutePath();
                String uri = "content://" + clientParcel.packageName + ".otvgwpssh";
                NativeHelper.spawnWatchdogWithCodes(lockFile, uri);
            } catch (Throwable tr) {
                if (BuildConfig.FORCE_LOG) {
                    L.e("Error to loop: ", tr);
                }
            }

            Looper.loop();

            android.os.Process.killProcess(android.os.Process.myPid());
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to call main: ", tr);
            }
        }
    }
}