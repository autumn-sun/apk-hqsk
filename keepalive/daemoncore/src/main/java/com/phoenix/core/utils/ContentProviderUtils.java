package com.phoenix.core.utils;

import static com.phoenix.utils.TransactionManager.IACTIVITY_MANAGER;
import static com.phoenix.utils.TransactionManager.TRANSACTION_openContentUri;
import static com.phoenix.utils.TransactionManager.initBinder;
import static com.phoenix.utils.TransactionManager.mRemote;

import android.content.Context;
import android.os.Parcel;

import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.phoenix.utils.L;
import com.phoenix.utils.TransactionManager;

public class ContentProviderUtils {

    private static Parcel _data = null;

    public static void setParcelData(String authString) {
        initBinder();
        _data = Parcel.obtain();
        _data.writeInterfaceToken(IACTIVITY_MANAGER);
        _data.writeString(authString);
    }

    public static boolean openContentUri(String authString) {
        if (BuildConfig.FORCE_LOG) {
            L.d("################################## - openContentUri: " + authString);
        }
        initBinder();
        if (TRANSACTION_openContentUri <= 0 || mRemote == null) {
            return false;
        }
        Parcel _reply = Parcel.obtain();
        try {
            setParcelData(authString);
            boolean retval = mRemote.transact(TRANSACTION_openContentUri, _data, _reply, 0);
            if (BuildConfig.FORCE_LOG) {
                L.d("[+] transact openContentUri: " + authString + " ==> [" + retval + "]");
            }
            return retval;
        } catch (Throwable tr) {
            if (BuildConfig.FORCE_LOG) {
                L.e("Error to transact openContentUri: ", tr);
            }
        } finally {
            if (_data != null) {
                _data.recycle();
                _data = null;
            }
            _reply.recycle();
        }
        return false;
    }

    /** 安装主进程 Provider，用于 force-stop 后拉起主进程 Application。 */
    public static void wakeMainProcess(String packageName) {
        openContentUri("content://" + packageName + "." + BuildConfig.AUTH_0);
        openContentUri("content://" + packageName + ".otvgwpssh");
    }

    /** API 33+ 优先 ContentResolver.query，避免 IActivityManager 事务码反射失败。 */
    public static void wakeMainProcess(Context context) {
        if (context == null) {
            return;
        }
        String pkg = context.getPackageName();
        // SmartPower 机型：ContentResolver.query 持 cursor 不关会把 main 钉在 adj=0 "(provider)"，
        // 阻断 inactive→idle→hibernation → 只在非 SmartPower 时才走此路径。
        // raw binder transact（下方 canTransact 分支）不持 cursor，force-stop 后仍需此路径拉起 MMPlugin，
        // 不受 SmartPower 限制。
        // [2026-07-06 A/B 实验] OPPO ColorOS 实测：非 MIUI SmartPower 机型此 query 腿同样把 main 顶到 adj=0
        // (ext-provider，注释 wakeMatrixProviders 后残留 33%)。作者机型门控漏了 ColorOS。禁 query 腿，
        // 仅保留下方 raw binder 复活腿(force-stop 拉 MMPlugin 必需，不持 cursor 不顶持久 adj0)。
        // 回退：去掉 "&& false" 即恢复。
        if (!SmartPowerEnv.isMiuiSmartPower(context) && !DaemonHolder.inMainProcess(context) && false) {
            wakeMainProcessViaResolver(context, "content://" + pkg + "." + BuildConfig.AUTH_0);
            wakeMainProcessViaResolver(context, "content://" + pkg + ".otvgwpssh");
        }
        if (TransactionManager.canTransact()) {
            wakeMainProcess(pkg);
        }
    }

    private static void wakeMainProcessViaResolver(Context context, String uriString) {
        try {
            context.getContentResolver().query(
                    android.net.Uri.parse(uriString), null, null, null, null);
        } catch (Throwable ignored) {
        }
    }
}
