package com.phoenix.core.component;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ProviderInfo;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;


import com.phoenix.core.BuildConfig;
import com.phoenix.core.DaemonHolder;
import com.phoenix.core.ProcessManager;
import com.phoenix.core.client.CoreManagerServer;
import com.phoenix.core.utils.ProviderWakeHelper;
import com.phoenix.core.utils.ServiceUtils;
import com.phoenix.core.utils.Utils;
import com.phoenix.utils.Intrinsics;

import java.util.concurrent.atomic.AtomicBoolean;

public abstract class DaemonP extends ContentProvider {

    public static final String METHOD_SET_ENABLE;
    public static final String METHOD_SET_EXTRA;
    public static final String EXTRA_VALUE;

    private static AtomicBoolean running = new AtomicBoolean();
    private String mAuthority;

    static {
        METHOD_SET_ENABLE = "enable";
        METHOD_SET_EXTRA = "start";
        EXTRA_VALUE = "value";
    }

    @Override
    public Bundle call(String method, String arg, Bundle bundle0) {
        if ((METHOD_SET_EXTRA.equals(method) || METHOD_SET_ENABLE.equals(method))
                && getContext() != null && CoreManagerServer.INSTANCE.isEnabled()) {
            ProviderWakeHelper.handleStart(getContext(), mAuthority);
        }
        return super.call(method, arg, bundle0);
    }

    @Override
    public int delete(Uri uri0, String s, String[] arr_s) {
        return 0;
    }

    @Override
    public String getType(Uri uri0) {
        return null;
    }

    @Override
    public Uri insert(Uri uri0, ContentValues contentValues0) {
        return null;
    }

    @Override
    public void attachInfo(Context context, ProviderInfo info) {
        if (info != null) {
            mAuthority = info.authority;
        }
        if (context != null) {
            DaemonHolder.restoreLevel(context);
        }
        super.attachInfo(context, info);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri0, String[] arr_s, String s, String[] arr_s1, String s1) {
        return null;
    }

    @Override
    public int update(Uri uri0, ContentValues contentValues0, String s, String[] arr_s) {
        return 0;
    }

    public static class P0 extends DaemonP {
        @Override
        public boolean onCreate() {
            Context context = getContext();
            if (context != null && CoreManagerServer.INSTANCE.isEnabled()) {
                DJobService.schedule(context, true);
                LJobService.schedule(context, true);
                if (DaemonHolder.inMainProcess(context)) {
                    DaemonHolder.notifyMainRevival(context);
                    DaemonHolder.schedulePulse(context);
                }
            }
            return super.onCreate();
        }
    }

    public static class P1 extends DaemonP {
    }

    public static class P2 extends DaemonP {
    }

    public static class P3 extends DaemonP {
    }

    public static class P4 extends DaemonP {

//        public static final String TAG;
//
//        static {
//            TAG = "ZZY_G_PROVIDER";
//        }

        @Override
        public void attachInfo(Context context, ProviderInfo info) {
            Intrinsics.checkNotNullExpressionValue(context, "context!!");
            super.attachInfo(context, info);
            boolean enabled = CoreManagerServer.INSTANCE.isEnabled();
            if (enabled && DaemonHolder.sLevel == DaemonHolder.KEEP_STRONG) {
                final Context finalContext = context;
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        new Runnable() {
                            @Override
                            public void run() {
                                ServiceUtils.fireService(finalContext, new Intent(finalContext, DaemonS.S4.class), false);
                            }
                        },
                        1200L);
            }
        }
    }

    public static class P5 extends DaemonP {

//        public static final String TAG;
//
//        static {
//            TAG = "ZZY_A_PROVIDER";
//        }

        @Override
        public void attachInfo(Context context, ProviderInfo info) {
            Intrinsics.checkNotNullExpressionValue(context, "context!!");
            super.attachInfo(context, info);
            boolean enabled = CoreManagerServer.INSTANCE.isEnabled();
            if (enabled && DaemonHolder.sLevel == DaemonHolder.KEEP_STRONG) {
                final Context finalContext = context;
                new android.os.Handler(android.os.Looper.getMainLooper()).postDelayed(
                        new Runnable() {
                            @Override
                            public void run() {
                                ServiceUtils.fireService(finalContext, new Intent(finalContext, DaemonS.S5.class), false);
                            }
                        },
                        1200L);
            }
        }
    }

    public static class P6 extends DaemonP {

//        public static final String TAG;
//
//        static {
//            TAG = "ZZY_G_SERVICE_PROVIDER";
//        }
    }

    public static class P7 extends DaemonP {

//        public static final String TAG;
//
//        static {
//            TAG = "ZZY_A_SERVICE_PROVIDER";
//        }
    }

    public static class P8 extends DaemonP {

//        public static final String TAG;
//
//        static {
//            TAG = "ZZY_LINKER_PROVIDER";
//        }
    }
}